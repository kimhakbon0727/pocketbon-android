package com.pocketbon.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** 폰 없이 돌릴 수 있는 순수 로직 테스트 (알람 시각 계산, 다시 알림 규칙, 번호 비교) */
class LogicTest {
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        Calendar.getInstance().apply { clear(); set(y, mo, d, h, mi, 0) }.timeInMillis

    // 2026-12-18 은 금요일
    @Test fun nextAt_todayIfLater() {
        assertEquals(at(2026, 11, 18, 18, 0), Clock.nextAt(18, 0, emptyList(), at(2026, 11, 18, 16, 0)))
    }

    @Test fun nextAt_tomorrowIfPassed() {
        assertEquals(at(2026, 11, 19, 7, 0), Clock.nextAt(7, 0, emptyList(), at(2026, 11, 18, 16, 0)))
    }

    @Test fun nextAt_sameMinuteGoesNextDay() {
        assertEquals(at(2026, 11, 19, 16, 0), Clock.nextAt(16, 0, emptyList(), at(2026, 11, 18, 16, 0)))
    }

    @Test fun nextAt_weekdaysSkipWeekend() {      // 금요일 저녁 → 월요일 아침 (평일 = 월~금 = 1..5)
        assertEquals(at(2026, 11, 21, 7, 0), Clock.nextAt(7, 0, listOf(1, 2, 3, 4, 5), at(2026, 11, 18, 16, 0)))
    }

    @Test fun nextAt_specificDay() {               // 일요일(0)만
        assertEquals(at(2026, 11, 20, 9, 30), Clock.nextAt(9, 30, listOf(0), at(2026, 11, 18, 16, 0)))
    }

    @Test fun snooze_limitedByCount() {
        val r = Ring("alarm", 1, "", snooze = true, snoozeMin = 5, snoozeMax = 3)
        assertTrue(r.canSnooze); assertEquals(3, r.remaining)
        val last = r.copy(snoozeCount = 2)
        assertTrue(last.canSnooze); assertEquals(1, last.remaining)
        val done = r.copy(snoozeCount = 3)
        assertFalse(done.canSnooze); assertEquals(0, done.remaining)
    }

    @Test fun snooze_offOrTimerNeverSnoozes() {
        assertFalse(Ring("alarm", 1, "", snooze = false).canSnooze)
        assertFalse(Ring("timer", 1, "", snooze = true).canSnooze)
    }

    @Test fun ofAlarm_defaultsAndClamp() {
        val r = Ring.ofAlarm(JSONObject("{\"id\":4,\"h\":7,\"m\":0}"))
        assertTrue(r.sound); assertTrue(r.vib); assertTrue(r.snooze)
        assertEquals(5, r.snoozeMin); assertEquals(3, r.snoozeMax); assertEquals(100, r.vol); assertEquals("", r.soundUri)
        val x = Ring.ofAlarm(JSONObject("{\"id\":4,\"snoozeMin\":999,\"snoozeMax\":0,\"vol\":1,\"sound\":false,\"rise\":true}"))
        assertEquals(60, x.snoozeMin); assertEquals(1, x.snoozeMax); assertEquals(10, x.vol); assertFalse(x.sound); assertTrue(x.rise)
    }

    @Test fun tail_ignoresFormat() {
        assertEquals(Util.tail("010-1234-5678"), Util.tail("+82 10 1234 5678"))
        assertEquals("12345678", Util.tail("01012345678"))
        assertEquals("114", Util.tail("114"))
        assertEquals("KB국민", Util.tail("KB국민"))        // 숫자가 없는 발신자는 그대로
    }
}
