package com.example

import com.example.data.Appointment
import com.example.data.TimeScheduleUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun filterFutureSlots_excludesPastAndCurrentMinuteSlotsOnToday() {
        val slots = listOf("10:00", "11:30", "14:00", "16:00", "19:30")
        // 2026-11-18 15:35 Asia/Shanghai
        val nowAt1535 = TimeScheduleUtils.parseSlotMillis("2026-11-18", "15:35")
        assertNotNull(nowAt1535)

        val todayFiltered = TimeScheduleUtils.filterFutureSlotsForDate(
            dateStr = "2026-11-18",
            slots = slots,
            nowMillis = nowAt1535!!
        )
        assertEquals(listOf("16:00", "19:30"), todayFiltered)

        // Tomorrow keeps all slots
        val tomorrowFiltered = TimeScheduleUtils.filterFutureSlotsForDate(
            dateStr = "2026-11-19",
            slots = slots,
            nowMillis = nowAt1535
        )
        assertEquals(slots, tomorrowFiltered)
    }

    @Test
    fun buildBookableDates_skipsTodayWhenAllTodaySlotsHavePassed() {
        val slots = listOf("10:00", "14:00", "16:30", "19:00")
        val nowLateNight = TimeScheduleUtils.parseSlotMillis("2026-11-18", "20:30")!!

        val dates = TimeScheduleUtils.buildBookableDates(
            slots = slots,
            nowMillis = nowLateNight,
            daysCount = 5
        )
        assertFalse(dates.contains("2026-11-18"))
        assertEquals("2026-11-19", dates.first())
        assertEquals(5, dates.size)
    }

    @Test
    fun isAppointmentUpcoming_distinguishesPastAndFutureAppointments() {
        val now = TimeScheduleUtils.parseSlotMillis("2026-11-18", "15:35")!!
        val pastAppt = Appointment(appointmentDate = "2026-11-18", timeSlot = "14:00")
        val futureAppt = Appointment(appointmentDate = "2026-11-18", timeSlot = "16:30")

        assertFalse(TimeScheduleUtils.isAppointmentUpcoming(pastAppt, now))
        assertTrue(TimeScheduleUtils.isAppointmentUpcoming(futureAppt, now))
    }
}
