package com.zcab.app

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Phase A primitives shared by schedule reminders and JSON backup/restore.
 * All user-entered schedule times are interpreted in Asia/Kolkata, independent
 * of the device/CI default timezone.
 */
data class ZCabJsonBackupEnvelope(
    val payload: String,
    val checksum: String,
    val exportedAtMillis: Long
)

data class ZCabRestoreCandidate(
    val documentPath: String,
    val storedTimestampMillis: Long?
)

object ZCabPhaseA {
    const val TIME_ZONE_ID = "Asia/Kolkata"
    private const val IST_EPOCH_DAY = "1970-01-01"

    private val timePatterns = listOf(
        "h:mm a", "hh:mm a",
        "H:mm", "HH:mm",
        "H:mm:ss", "HH:mm:ss"
    )

    /** Returns an epoch-millisecond value representing this local time on 1970-01-01 IST. */
    fun parsePickupTimeMillis(value: String): Long {
        val input = value.trim()
        require(input.isNotEmpty()) { "Pickup time is empty" }
        for (pattern in timePatterns) {
            val formatter = SimpleDateFormat("$IST_EPOCH_DAY $pattern", Locale.ENGLISH).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone(TIME_ZONE_ID)
            }
            val position = ParsePosition(0)
            val parsed = formatter.parse("$IST_EPOCH_DAY $input", position)
            if (parsed != null && position.index == "$IST_EPOCH_DAY $input".length) return parsed.time
        }
        throw IllegalArgumentException("Unsupported pickup time: $value")
    }

    /** Normalizes any supported pickup-time input to the stored 24-hour HH:mm format. */
    fun normalizePickupTime(value: String): String {
        val instant = Date(parsePickupTimeMillis(value))
        return SimpleDateFormat("HH:mm", Locale.ENGLISH).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone(TIME_ZONE_ID)
        }.format(instant)
    }

    /** Converts seconds or milliseconds to epoch milliseconds without changing the instant. */
    fun normalizeEpochMillis(value: Long): Long =
        if (kotlin.math.abs(value) < 100_000_000_000L) value * 1_000L else value

    /**
     * Canonical JSON for JSON-compatible maps/lists/primitives. Object keys are
     * sorted recursively; envelope metadata must never be included in payload.
     */
    fun canonicalJson(value: Any?): String = when (value) {
        null -> "null"
        is String -> quoteJson(value)
        is Boolean -> value.toString()
        is Byte, is Short, is Int, is Long -> value.toString()
        is Float -> {
            require(value.isFinite()) { "Non-finite JSON number" }
            value.toString()
        }
        is Double -> {
            require(value.isFinite()) { "Non-finite JSON number" }
            value.toString()
        }
        is Map<*, *> -> {
            val entries = value.entries.map { entry ->
                val key = entry.key as? String ?: throw IllegalArgumentException("JSON object keys must be strings")
                key to entry.value
            }.sortedBy { it.first }
            entries.joinToString(prefix = "{", postfix = "}", separator = ",") {
                quoteJson(it.first) + ":" + canonicalJson(it.second)
            }
        }
        is Iterable<*> -> value.joinToString(prefix = "[", postfix = "]", separator = ",") { canonicalJson(it) }
        is Array<*> -> value.joinToString(prefix = "[", postfix = "]", separator = ",") { canonicalJson(it) }
        else -> throw IllegalArgumentException("Unsupported JSON value: ${value::class.java.name}")
    }

    /** SHA-256 of canonical payload bytes only; exportedAt/checksum stay outside this input. */
    fun sha256Payload(canonicalPayload: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonicalPayload.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPayload(canonicalPayload: String, expectedChecksum: String): Boolean {
        if (!expectedChecksum.matches(Regex("^[0-9a-fA-F]{64}$"))) return false
        val actual = sha256Payload(canonicalPayload)
        return MessageDigest.isEqual(
            actual.lowercase(Locale.ROOT).toByteArray(StandardCharsets.US_ASCII),
            expectedChecksum.lowercase(Locale.ROOT).toByteArray(StandardCharsets.US_ASCII)
        )
    }

    /** The checksum covers payload only; exportedAtMillis and checksum are envelope metadata. */
    fun createJsonBackupEnvelope(payload: Any?, exportedAtMillis: Long): ZCabJsonBackupEnvelope {
        require(exportedAtMillis > 0L) { "Backup export timestamp must be positive" }
        val canonicalPayload = canonicalJson(payload)
        return ZCabJsonBackupEnvelope(canonicalPayload, sha256Payload(canonicalPayload), exportedAtMillis)
    }

    fun verifyJsonBackupEnvelope(envelope: ZCabJsonBackupEnvelope): String {
        require(envelope.exportedAtMillis > 0L) { "Backup export timestamp is invalid" }
        require(verifyPayload(envelope.payload, envelope.checksum)) { "Backup checksum mismatch; no data was restored" }
        return envelope.payload
    }

    /** Only the duty collections included in the export are eligible for restore. */
    fun isRestorableDocumentPath(path: String): Boolean {
        val parts = path.split('/').filter { it.isNotBlank() }
        return (parts.size == 2 && parts[0] == "dutyHistory" && parts[1].isNotBlank())
            || (parts.size == 2 && parts[0] == "dutyGroupControls" && parts[1].isNotBlank())
            || (parts.size == 4 && parts[0] == "dutyGroupControls"
                && parts[1].isNotBlank() && parts[2] == "students" && parts[3].isNotBlank())
    }

    /**
     * Verify the envelope before invoking the writer. Candidates must be collected
     * with reads only; the writer receives only allow-listed records older than backup.
     */
    fun <T> restoreVerifiedJsonBackup(
        envelope: ZCabJsonBackupEnvelope,
        candidates: List<ZCabRestoreCandidate>,
        writer: (String, Long, List<ZCabRestoreCandidate>) -> T
    ): T {
        val verifiedPayload = verifyJsonBackupEnvelope(envelope)
        val eligible = candidates.filter { candidate ->
            isRestorableDocumentPath(candidate.documentPath)
                && shouldRestore(candidate.storedTimestampMillis, envelope.exportedAtMillis)
        }
        return writer(verifiedPayload, envelope.exportedAtMillis, eligible)
    }

    /** Restore only when the stored record is strictly older than the backup. */
    fun shouldRestore(storedTimestampMillis: Long?, backupTimestampMillis: Long): Boolean =
        storedTimestampMillis == null || storedTimestampMillis < backupTimestampMillis

    private fun quoteJson(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }
}
