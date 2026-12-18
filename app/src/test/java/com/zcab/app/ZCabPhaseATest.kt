package com.zcab.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ZCabPhaseATest {
    @Test fun parses12HourAnd24HourPickupTimesToSameIstInstant() {
        val twelveHour = ZCabPhaseA.parsePickupTimeMillis("03:15 PM")
        val shortTwelveHour = ZCabPhaseA.parsePickupTimeMillis("3:15 PM")
        val twentyFourHour = ZCabPhaseA.parsePickupTimeMillis("15:15")
        assertEquals(twelveHour, shortTwelveHour)
        assertEquals(twelveHour, twentyFourHour)
        assertEquals("15:15", ZCabPhaseA.normalizePickupTime("03:15 PM"))
        assertEquals("15:15", ZCabPhaseA.normalizePickupTime("15:15"))
    }

    @Test fun parsesSecondsAndRejectsInvalidClockValues() {
        val withSeconds = ZCabPhaseA.parsePickupTimeMillis("15:15:00")
        assertEquals(ZCabPhaseA.parsePickupTimeMillis("03:15 PM"), withSeconds)
        try {
            ZCabPhaseA.parsePickupTimeMillis("15:75")
            throw AssertionError("Invalid minutes should be rejected")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun istOffsetIsAppliedEvenWhenDefaultTimezoneIsUtc() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val parsed = ZCabPhaseA.parsePickupTimeMillis("03:15 PM")
            // 15:15 Asia/Kolkata = 09:45 UTC on the same date.
            assertEquals(9 * 60 * 60 * 1000L + 45 * 60 * 1000L, parsed)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test fun parsesPickupTimeWithAsiaKolkataAsTheDefaultTimezone() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            assertEquals(9 * 60 * 60 * 1000L + 45 * 60 * 1000L,
                ZCabPhaseA.parsePickupTimeMillis("3:15 PM"))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test fun epochSecondsAndMillisecondsNormalizeToSameInstant() {
        val seconds = 1_797_000_000L
        assertEquals(seconds * 1000L, ZCabPhaseA.normalizeEpochMillis(seconds))
        assertEquals(seconds * 1000L, ZCabPhaseA.normalizeEpochMillis(seconds * 1000L))
    }

    @Test fun canonicalPayloadSortsKeysAndChecksumExcludesEnvelopeMetadata() {
        val payloadA = ZCabPhaseA.canonicalJson(mapOf("z" to 1, "a" to mapOf("b" to true, "a" to "x")))
        val payloadB = ZCabPhaseA.canonicalJson(mapOf("a" to mapOf("a" to "x", "b" to true), "z" to 1))
        assertEquals(payloadA, payloadB)
        val checksum = ZCabPhaseA.sha256Payload(payloadA)
        assertTrue(ZCabPhaseA.verifyPayload(payloadB, checksum))
        assertFalse(ZCabPhaseA.verifyPayload(payloadB, "0".repeat(64)))
    }


    @Test fun badBackupChecksumNeverInvokesRestoreWriter() {
        val envelope = ZCabPhaseA.createJsonBackupEnvelope(mapOf("groups" to listOf(1, 2)), 1_797_000_000_000L)
            .copy(checksum = "0".repeat(64))
        var writeCalls = 0
        try {
            ZCabPhaseA.restoreVerifiedJsonBackup(envelope, emptyList()) { _, _, _ ->
                writeCalls++
            }
            throw AssertionError("Bad checksum must fail")
        } catch (_: IllegalArgumentException) { }
        assertEquals(0, writeCalls)
    }

    @Test fun restorePlanOnlyAllowsDutyCollectionsAndSkipsNewerOrEqualRecords() {
        val envelope = ZCabPhaseA.createJsonBackupEnvelope(mapOf("records" to 1), 1_797_000_000_000L)
        val candidates = listOf(
            ZCabRestoreCandidate("dutyGroupControls/anjuman_school_morning", 1_796_999_999_999L),
            ZCabRestoreCandidate("dutyGroupControls/anjuman_school_morning/students/student1", 1_797_000_000_000L),
            ZCabRestoreCandidate("users/driver1", null),
            ZCabRestoreCandidate("dutyHistory/event1", null)
        )
        var selected: List<ZCabRestoreCandidate> = emptyList()
        ZCabPhaseA.restoreVerifiedJsonBackup(envelope, candidates) { _, _, eligible -> selected = eligible }
        assertEquals(listOf("dutyGroupControls/anjuman_school_morning", "dutyHistory/event1"), selected.map { it.documentPath })
    }

    @Test fun restoreSkipsEqualOrNewerStoredTimestamps() {
        val backupTimestamp = 1_797_000_000_000L
        assertTrue(ZCabPhaseA.shouldRestore(null, backupTimestamp))
        assertTrue(ZCabPhaseA.shouldRestore(backupTimestamp - 1, backupTimestamp))
        assertFalse(ZCabPhaseA.shouldRestore(backupTimestamp, backupTimestamp))
        assertFalse(ZCabPhaseA.shouldRestore(backupTimestamp + 1, backupTimestamp))
    }
}
