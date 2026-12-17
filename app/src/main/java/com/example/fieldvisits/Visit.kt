package com.example.fieldvisits

/** A visit saved on this device, including its local sync state. */
data class Visit(
    val id: Long,
    val shopName: String,
    val outcome: String,
    val note: String,
    val createdAt: Long,
    val synced: Boolean,
    val attempts: Int
)

/** Outcomes offered by the visit form. */
object VisitOutcomes {
    val all: List<String> = listOf("Order placed", "Follow-up needed", "Owner unavailable", "No sale")
}
