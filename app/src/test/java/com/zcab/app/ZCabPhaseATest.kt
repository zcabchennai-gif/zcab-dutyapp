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

    @Test fun restoreSkipsEqualOrNewerStoredTimestamps() {
        val backupTimestamp = 1_797_000_000_000L
        assertTrue(ZCabPhaseA.shouldRestore(null, backupTimestamp))
        assertTrue(ZCabPhaseA.shouldRestore(backupTimestamp - 1, backupTimestamp))
        assertFalse(ZCabPhaseA.shouldRestore(backupTimestamp, backupTimestamp))
        assertFalse(ZCabPhaseA.shouldRestore(backupTimestamp + 1, backupTimestamp))
    }
}
