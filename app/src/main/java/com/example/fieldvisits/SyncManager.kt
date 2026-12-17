package com.example.fieldvisits

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.Build
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Simulates a remote endpoint: each visit fails its first request, then accepts retries. */
class FakeVisitEndpoint {
    private val attemptByVisit = mutableMapOf<Long, Int>()

    @Synchronized
    fun send(visit: Visit): Boolean {
        val attempt = (attemptByVisit[visit.id] ?: 0) + 1
        attemptByVisit[visit.id] = attempt
        return attempt > 1
    }
}

/** Retries pending local rows when connected, with a bounded exponential delay. */
class SyncManager(context: Context, private val database: VisitDatabase, private val onChanged: () -> Unit) {
    private val appContext = context.applicationContext
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val endpoint = FakeVisitEndpoint()
    private var retryCount = 0
    private var closed = false

    private val retryRunnable = Runnable { syncPending() }
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            syncPending()
        }
    }

    init {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            }
        } catch (_: RuntimeException) {
            // Some emulator images restrict callback registration; app-start retry still works.
        }
        syncPending()
    }

    /** Starts a sync pass on a background thread if a network is available. */
    fun syncPending() {
        if (closed || !hasNetwork()) return
        executor.execute {
            val pending = database.getPendingVisits()
            pending.forEach { visit ->
                val accepted = try {
                    endpoint.send(visit)
                } catch (_: RuntimeException) {
                    false
                }
                database.recordSyncAttempt(visit.id, accepted)
            }
            if (database.getPendingVisits().isNotEmpty()) scheduleRetry() else retryCount = 0
            handler.post(onChanged)
        }
    }

    /** Stops background work and releases network callbacks when the activity closes. */
    fun close() {
        closed = true
        handler.removeCallbacks(retryRunnable)
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: RuntimeException) {
            // Callback registration may have been unavailable on this device.
        }
        executor.shutdownNow()
    }

    private fun scheduleRetry() {
        retryCount = (retryCount + 1).coerceAtMost(MAX_RETRY_EXPONENT)
        val delayMillis = INITIAL_RETRY_DELAY_MS * (1L shl (retryCount - 1))
        handler.removeCallbacks(retryRunnable)
        handler.postDelayed(retryRunnable, delayMillis.coerceAtMost(MAX_RETRY_DELAY_MS))
    }

    private fun hasNetwork(): Boolean {
        val activeNetwork = connectivityManager?.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        private const val INITIAL_RETRY_DELAY_MS = 1_500L
        private const val MAX_RETRY_DELAY_MS = 60_000L
        private const val MAX_RETRY_EXPONENT = 6
    }
}
