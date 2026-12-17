package app.focusguard.phone.core

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Reads an HTTP "Date" header. Dates before 2024 are refused (a broken server or clock). */
object HttpDate {
    fun parse(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        return try {
            val t = ZonedDateTime.parse(header.trim(), DateTimeFormatter.RFC_1123_DATE_TIME)
            if (t.year < 2024) null else t.toInstant().toEpochMilli()
        } catch (e: Exception) { null }
    }
}
