package com.express.pickup.core

import kotlinx.serialization.Serializable

enum class AppTab {
    EXCLUSIVE,
    PICKUP,
}

@Serializable
data class ExclusiveCodeItem(
    val id: String,
    val code: String,
    val label: String = "",
    val imagePath: String = "",
    val createdAt: Long = 0L,
)

@Serializable
data class PickupCodeItem(
    val id: String,
    val code: String,
    val label: String = "",
    val source: String = "manual",
    val createdAt: Long = 0L,
)

@Serializable
data class PickedHistoryItem(
    val id: String,
    val code: String,
    val label: String = "",
    val source: String = "manual",
    val reason: String = "picked",
    val createdAt: Long = 0L,
    val handledAt: Long = 0L,
)

@Serializable
data class IllustrationSettings(
    val enabled: Boolean = true,
    val imagePath: String = "",
)

@Serializable
data class PlatformOrderState(
    val identity: List<String> = emptyList(),
    val pickup: List<String> = emptyList(),
)

data class RawMessageRecord(
    val source: String = "notification",
    val app: String = "",
    val address: String = "",
    val title: String = "",
    val text: String = "",
    val body: String = "",
    val timestamp: Long? = null,
    val date: Long? = null,
)

data class ParsedArrival(
    val code: String,
    val label: String,
    val source: String,
    val sourceApp: String,
    val timestamp: Long,
    val snippet: String,
)

data class ParsedCompleted(
    val code: String,
    val source: String,
    val sourceApp: String,
    val timestamp: Long,
    val snippet: String,
)

data class ParseResult(
    val arrivals: List<ParsedArrival>,
    val completed: List<ParsedCompleted>,
)

data class ImportPreviewItem(
    val code: String,
    val label: String,
    val source: String,
    val timestamp: Long,
    val duplicate: Boolean,
    val previouslyHandled: Boolean,
    val selected: Boolean,
)

data class AutoImportStatus(
    val hasSmsPermission: Boolean = false,
    val smsAutoSync: Boolean = true,
    val smsScanDays: Int = 7,
    val hasNotificationAccess: Boolean = false,
    val isNotifyConnected: Boolean = false,
    val notifyEnabled: Boolean = true,
    val notifyCapturedCount: Int = 0,
    val pendingCount: Int = 0,
    val lastSmsSyncTs: Long = 0L,
    val lastNotifyTs: Long = 0L,
    val smsIgnoreBeforeTs: Long = 0L,
)
