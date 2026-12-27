package com.zhigeng.app.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formats {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val due = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
    private val dueWithYear = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)
    private val compact = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
    private val sourceTime = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
    private val historyTime = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
    private val dateTitle = DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)
    private val shortDate = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)

    fun dueLabel(millis: Long?, referenceYear: Int? = null): String {
        if (millis == null) return "截止时间待定"
        val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
        return if (referenceYear != null && dt.year != referenceYear) {
            dt.format(dueWithYear)
        } else {
            dt.format(due)
        }
    }

    fun compactLabel(millis: Long): String =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone).format(compact)

    fun noticeDate(millis: Long): String =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone).toLocalDate().format(shortDate)

    fun sourceLabel(millis: Long): String = sourceTime.format(local(millis))

    fun historyLabel(millis: Long): String = historyTime.format(local(millis))

    fun todayTitle(millis: Long): String = dateTitle.format(local(millis))

    fun local(millis: Long): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    fun millis(dt: LocalDateTime): Long = dt.atZone(zone).toInstant().toEpochMilli()
}
