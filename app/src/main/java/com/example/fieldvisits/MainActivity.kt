package com.example.fieldvisits

import android.app.Activity
import android.app.Dialog
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Main entry point for the two-screen field visit logging flow. */
class MainActivity : Activity() {
    private lateinit var database: VisitDatabase
    private lateinit var syncManager: SyncManager
    private lateinit var rootLayout: LinearLayout
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var showingForm = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = COLOR_BACKGROUND
        window.navigationBarColor = COLOR_BACKGROUND
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        database = VisitDatabase(applicationContext)
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BACKGROUND)
        }
        setContentView(rootLayout)
        syncManager = SyncManager(this, database) {
            if (!isFinishing && !isDestroyed && !showingForm) showVisits()
        }
        showVisits()
    }

    override fun onDestroy() {
        if (::syncManager.isInitialized) syncManager.close()
        ioExecutor.shutdown()
        super.onDestroy()
    }

    private fun showVisits() {
        showingForm = false
        rootLayout.removeAllViews()
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        scroll.addView(content)
        rootLayout.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(label("FIELD NOTES", 12, COLOR_GREEN, bold = true))
        content.addView(label("Today's visits", 30, COLOR_INK, bold = true), topMargin(6))

        ioExecutor.execute {
            val visits = database.getTodayVisits()
            runOnUiThread {
                if (isFinishing || showingForm) return@runOnUiThread
                val pendingCount = visits.count { !it.synced }
                val summary = if (pendingCount == 0) "${visits.size} visits  ·  All synced"
                else "${visits.size} visits  ·  $pendingCount waiting to sync"
                content.addView(label(summary, 14, COLOR_MUTED), topMargin(6))
                content.addView(View(this).apply { setBackgroundColor(COLOR_LINE) }, spacedHeight(22))

                if (visits.isEmpty()) {
                    val emptyCard = card()
                    emptyCard.addView(label("A fresh start", 19, COLOR_INK, bold = true))
                    emptyCard.addView(label("Your visits will appear here. They’re saved on this phone, even without signal.", 14, COLOR_MUTED), topMargin(8))
                    content.addView(emptyCard, bottomMargin(16))
                } else {
                    visits.forEach { visit ->
                        content.addView(createVisitCard(visit), bottomMargin(12))
                    }
                }
            }
        }

        val addButton = Button(this).apply {
            text = "＋  Log a visit"
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(COLOR_GREEN)
            setOnClickListener { showVisitForm() }
        }
        rootLayout.addView(addButton, LinearLayout.LayoutParams(-1, dp(58)).apply {
            setMargins(dp(24), dp(8), dp(24), dp(20))
        })
    }

    private fun createVisitCard(visit: Visit): LinearLayout {
        val container = card()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = label(visit.shopName, 17, COLOR_INK, bold = true)
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(statusPill(visit.synced, visit.attempts))
        container.addView(header)
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(visit.createdAt))
        container.addView(label("${visit.outcome}  ·  $time", 13, COLOR_MUTED), topMargin(9))
        if (visit.note.isNotBlank()) container.addView(label(visit.note, 14, COLOR_INK), topMargin(10))
        return container
    }

    private fun statusPill(synced: Boolean, attempts: Int): TextView = TextView(this).apply {
        text = if (synced) "✓ Synced" else if (attempts > 0) "↻ Retrying" else "◷ Waiting"
        textSize = 12f
        setTypeface(null, Typeface.BOLD)
        setTextColor(if (synced) COLOR_GREEN else COLOR_AMBER)
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setBackgroundColor(if (synced) COLOR_GREEN_LIGHT else COLOR_AMBER_LIGHT)
    }

    private fun showVisitForm() {
        showingForm = true
        rootLayout.removeAllViews()
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(24))
        }
        scroll.addView(content)
        rootLayout.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val backButton = TextView(this).apply {
            text = "‹"
            isAllCaps = false
            textSize = 35f
            setTextColor(COLOR_GREEN)
            backgroundTintList = android.content.res.ColorStateList.valueOf(COLOR_BACKGROUND)
            setOnClickListener { showVisits() }
        }
        content.addView(backButton, LinearLayout.LayoutParams(-2, dp(44)))
        content.addView(label("Log a visit", 29, COLOR_INK, bold = true), topMargin(8))
        content.addView(label("The visit is saved here first and syncs when you’re back online.", 14, COLOR_MUTED), topMargin(7))

        content.addView(label("Shop name", 14, COLOR_INK, bold = true), topMargin(26))
        val shopInput = EditText(this).apply {
            hint = "e.g. Greenway Stores"
            setSingleLine(true)
            textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setPadding(dp(14), dp(11), dp(14), dp(11))
            setBackgroundColor(Color.WHITE)
        }
        content.addView(shopInput, topMargin(8))

        content.addView(label("Outcome", 14, COLOR_INK, bold = true), topMargin(20))
        var selectedOutcome = VisitOutcomes.all.first()
        val outcomeSelector = TextView(this).apply {
            text = "$selectedOutcome   ▾"
            textSize = 16f
            setTextColor(COLOR_INK)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            minHeight = dp(52)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), COLOR_LINE)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                showOutcomeBottomSheet(selectedOutcome) { outcome ->
                    selectedOutcome = outcome
                    text = "$selectedOutcome   ▾"
                }
            }
        }
        content.addView(outcomeSelector, topMargin(8))

        content.addView(label("Note (optional)", 14, COLOR_INK, bold = true), topMargin(20))
        val noteInput = EditText(this).apply {
            hint = "Add a detail for later…"
            minLines = 3
            gravity = Gravity.TOP
            textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(Color.WHITE)
        }
        content.addView(noteInput, topMargin(8))

        val saveButton = Button(this).apply {
            text = "Save visit"
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(COLOR_GREEN)
            setOnClickListener clickListener@{ clickedView ->
                val shopName = shopInput.text?.toString()?.trim().orEmpty()
                if (shopName.isBlank()) {
                    shopInput.error = "Enter a shop name"
                    shopInput.requestFocus()
                    return@clickListener
                }
                val clickedButton = clickedView as? Button ?: return@clickListener
                clickedButton.isEnabled = false
                val outcome = selectedOutcome
                val note = noteInput.text?.toString()?.trim().orEmpty()
                ioExecutor.execute {
                    try {
                        database.insertVisit(shopName, outcome, note, System.currentTimeMillis())
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                                ?.hideSoftInputFromWindow(shopInput.windowToken, 0)
                            Toast.makeText(this@MainActivity, "Visit saved on this phone", Toast.LENGTH_SHORT).show()
                            showVisits()
                            syncManager.syncPending()
                        }
                    } catch (_: RuntimeException) {
                        runOnUiThread {
                            clickedButton.isEnabled = true
                            Toast.makeText(this@MainActivity, "Could not save visit. Please try again.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        rootLayout.addView(saveButton, LinearLayout.LayoutParams(-1, dp(58)).apply {
            setMargins(dp(24), dp(8), dp(24), dp(20))
        })
    }

    /** Shows the available visit outcomes in a bottom-aligned selection sheet. */
    private fun showOutcomeBottomSheet(
        selectedOutcome: String,
        onOutcomeSelected: (String) -> Unit
    ) {
        val dialog = Dialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(16))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadii = floatArrayOf(
                    dp(22).toFloat(), dp(22).toFloat(),
                    dp(22).toFloat(), dp(22).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
        }
        sheet.addView(
            label("Choose outcome", 20, COLOR_INK, bold = true),
            LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(dp(24), dp(12), dp(24), dp(16))
            }
        )
        sheet.addView(View(this).apply { setBackgroundColor(COLOR_LINE) }, spacedHeight(1))

        VisitOutcomes.all.forEach { outcome ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(24), dp(8), dp(24), dp(8))
                minimumHeight = dp(56)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    onOutcomeSelected(outcome)
                    dialog.dismiss()
                }
            }
            row.addView(label(outcome, 16, COLOR_INK), LinearLayout.LayoutParams(0, -2, 1f))
            if (outcome == selectedOutcome) {
                row.addView(label("✓", 18, COLOR_GREEN, bold = true))
            }
            sheet.addView(row, LinearLayout.LayoutParams(-1, -2))
        }

        dialog.setContentView(sheet)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.32f }
        }
    }
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setBackgroundColor(Color.WHITE)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun topMargin(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(value) }
    private fun bottomMargin(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(value) }
    private fun spacedHeight(value: Int) = LinearLayout.LayoutParams(-1, dp(value))

    companion object {
        private const val COLOR_BACKGROUND = 0xFFF5F7F4.toInt()
        private const val COLOR_GREEN = 0xFF1C6B57.toInt()
        private const val COLOR_GREEN_LIGHT = 0xFFE4F1EC.toInt()
        private const val COLOR_INK = 0xFF1E2925.toInt()
        private const val COLOR_MUTED = 0xFF69746F.toInt()
        private const val COLOR_LINE = 0xFFE1E7E3.toInt()
        private const val COLOR_AMBER = 0xFF93651B.toInt()
        private const val COLOR_AMBER_LIGHT = 0xFFFFF2D9.toInt()
    }
}
