package com.example.core.utils

import com.example.core.constants.AppConstants
import com.example.domain.models.DateRangePreset
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class EpochRange(val startMillis: Long, val endMillis: Long)

object DateTimeHelper {
  private val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()
  val istTimeZone: TimeZone = TimeZone.getTimeZone(AppConstants.DEFAULT_TIMEZONE)

  fun formatDateIst(epochMillis: Long, pattern: String = "dd MMM yyyy"): String {
    val formatter = SimpleDateFormat(pattern, indiaLocale)
    formatter.timeZone = istTimeZone
    return formatter.format(Date(epochMillis))
  }

  fun formatDateTimeIst(epochMillis: Long): String {
    val formatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", indiaLocale)
    formatter.timeZone = istTimeZone
    return formatter.format(Date(epochMillis))
  }

  fun startOfDayIst(epochMillis: Long): Long {
    val cal = Calendar.getInstance(istTimeZone).apply {
      timeInMillis = epochMillis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
  }

  fun endOfDayIst(epochMillis: Long): Long {
    val cal = Calendar.getInstance(istTimeZone).apply {
      timeInMillis = epochMillis
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
  }

  fun addDaysIst(epochMillis: Long, days: Int): Long {
    val cal = Calendar.getInstance(istTimeZone).apply {
      timeInMillis = epochMillis
      add(Calendar.DAY_OF_YEAR, days)
    }
    return cal.timeInMillis
  }

  fun daysBetweenIst(startMillis: Long, endMillis: Long): Int {
    val s = startOfDayIst(startMillis)
    val e = startOfDayIst(endMillis)
    return ((e - s) / 86_400_000L).toInt()
  }

  fun rangeForPreset(preset: DateRangePreset, nowMillis: Long = System.currentTimeMillis()): EpochRange {
    val cal = Calendar.getInstance(istTimeZone).apply { timeInMillis = nowMillis }
    return when (preset) {
      DateRangePreset.TODAY -> EpochRange(startOfDayIst(nowMillis), endOfDayIst(nowMillis))
      DateRangePreset.YESTERDAY -> {
        val y = addDaysIst(nowMillis, -1)
        EpochRange(startOfDayIst(y), endOfDayIst(y))
      }
      DateRangePreset.THIS_WEEK -> {
        val weekCal = Calendar.getInstance(istTimeZone).apply {
          timeInMillis = nowMillis
          firstDayOfWeek = Calendar.MONDAY
          set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        EpochRange(startOfDayIst(weekCal.timeInMillis), endOfDayIst(nowMillis))
      }
      DateRangePreset.THIS_MONTH -> {
        val monthCal = Calendar.getInstance(istTimeZone).apply {
          timeInMillis = nowMillis
          set(Calendar.DAY_OF_MONTH, 1)
        }
        EpochRange(startOfDayIst(monthCal.timeInMillis), endOfDayIst(nowMillis))
      }
      DateRangePreset.PREVIOUS_MONTH -> {
        val startCal = Calendar.getInstance(istTimeZone).apply {
          timeInMillis = nowMillis
          add(Calendar.MONTH, -1)
          set(Calendar.DAY_OF_MONTH, 1)
        }
        val endCal = Calendar.getInstance(istTimeZone).apply {
          timeInMillis = startCal.timeInMillis
          set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        EpochRange(startOfDayIst(startCal.timeInMillis), endOfDayIst(endCal.timeInMillis))
      }
      DateRangePreset.FINANCIAL_YEAR -> {
        val month = cal.get(Calendar.MONTH)
        val fyStartYear = if (month >= Calendar.APRIL) cal.get(Calendar.YEAR) else cal.get(Calendar.YEAR) - 1
        val fyStart = Calendar.getInstance(istTimeZone).apply {
          set(fyStartYear, Calendar.APRIL, 1, 0, 0, 0)
          set(Calendar.MILLISECOND, 0)
        }
        val fyEnd = Calendar.getInstance(istTimeZone).apply {
          set(fyStartYear + 1, Calendar.MARCH, 31, 23, 59, 59)
          set(Calendar.MILLISECOND, 999)
        }
        EpochRange(fyStart.timeInMillis, fyEnd.timeInMillis)
      }
      DateRangePreset.CUSTOM -> EpochRange(startOfDayIst(nowMillis), endOfDayIst(nowMillis))
    }
  }
}
