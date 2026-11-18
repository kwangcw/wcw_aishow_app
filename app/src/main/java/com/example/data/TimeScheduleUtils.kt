package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Unified salon schedule clock & future-only slot filtering utility.
 * Uses China Standard Time (Asia/Shanghai, UTC+8) matching Aixiu Salon store hours
 * so cloud emulators in any server region never expose past dates or past time slots.
 */
object TimeScheduleUtils {

    val SALON_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    private val TIME_REGEX = Regex("""(\d{1,2}:\d{2})""")

    fun currentDateTimeLabel(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.US).apply {
            timeZone = SALON_TIME_ZONE
        }
        return sdf.format(Date(nowMillis))
    }

    fun currentClockHm(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = SALON_TIME_ZONE
        }
        return sdf.format(Date(nowMillis))
    }

    fun dateStringWithOffset(
        daysOffset: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val cal = Calendar.getInstance(SALON_TIME_ZONE).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, daysOffset)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = SALON_TIME_ZONE
        }
        return sdf.format(cal.time)
    }

    fun todayDateString(nowMillis: Long = System.currentTimeMillis()): String =
        dateStringWithOffset(0, nowMillis)

    fun tomorrowDateString(nowMillis: Long = System.currentTimeMillis()): String =
        dateStringWithOffset(1, nowMillis)

    fun parseSlotMillis(dateStr: String, slotStr: String): Long? {
        val cleanDate = dateStr.trim()
        val timeMatch = TIME_REGEX.find(slotStr.trim())?.value ?: return null
        if (cleanDate.length != 10) return null
        val normalizedTime = if (timeMatch.indexOf(':') == 1) "0$timeMatch" else timeMatch
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                timeZone = SALON_TIME_ZONE
                isLenient = false
            }
            sdf.parse("$cleanDate $normalizedTime")?.time
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns true ONLY if [dateStr] + [slotStr] is strictly in the future
     * (at least 1 minute after [nowMillis]).
     */
    fun isFutureSlot(
        dateStr: String,
        slotStr: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val slotMillis = parseSlotMillis(dateStr, slotStr) ?: return false
        return slotMillis > (nowMillis + 60_000L)
    }

    /**
     * Filters [slots] on [dateStr] so any slot at or before [nowMillis] is excluded.
     */
    fun filterFutureSlotsForDate(
        dateStr: String,
        slots: List<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> = slots.filter { slot -> isFutureSlot(dateStr, slot, nowMillis) }

    /**
     * Builds upcoming bookable dates ("yyyy-MM-dd"):
     * Includes today ONLY if today still has at least one future slot in [slots];
     * otherwise starts from tomorrow. Past dates are never included.
     */
    fun buildBookableDates(
        slots: List<String>,
        nowMillis: Long = System.currentTimeMillis(),
        daysCount: Int = 6
    ): List<String> {
        val effectiveSlots = slots.ifEmpty { listOf("10:00", "14:00", "16:30", "19:00") }
        val today = todayDateString(nowMillis)
        val hasRemainingToday = filterFutureSlotsForDate(today, effectiveSlots, nowMillis).isNotEmpty()
        val startOffset = if (hasRemainingToday) 0 else 1
        return (startOffset until (startOffset + daysCount)).map { offset ->
            dateStringWithOffset(offset, nowMillis)
        }
    }

    fun formatDateChipLabel(
        dateStr: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val today = todayDateString(nowMillis)
        val tomorrow = dateStringWithOffset(1, nowMillis)
        val dayAfter = dateStringWithOffset(2, nowMillis)
        val shortMd = if (dateStr.length >= 10) dateStr.substring(5) else dateStr
        return when (dateStr) {
            today -> "今日 $shortMd"
            tomorrow -> "明日 $shortMd"
            dayAfter -> "后天 $shortMd"
            else -> {
                val weekday = parseWeekdayLabel(dateStr)
                if (weekday.isNotEmpty()) "$weekday $shortMd" else shortMd
            }
        }
    }

    private fun parseWeekdayLabel(dateStr: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = SALON_TIME_ZONE
                isLenient = false
            }
            val parsed = sdf.parse(dateStr) ?: return ""
            val cal = Calendar.getInstance(SALON_TIME_ZONE).apply { time = parsed }
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.SUNDAY -> "周日"
                Calendar.MONDAY -> "周一"
                Calendar.TUESDAY -> "周二"
                Calendar.WEDNESDAY -> "周三"
                Calendar.THURSDAY -> "周四"
                Calendar.FRIDAY -> "周五"
                Calendar.SATURDAY -> "周六"
                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun isAppointmentUpcoming(
        appointment: Appointment,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val slotMillis = parseSlotMillis(appointment.appointmentDate, appointment.timeSlot)
            ?: return true
        return slotMillis >= nowMillis
    }
}
