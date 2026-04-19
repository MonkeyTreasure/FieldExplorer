package com.fieldexplorer.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val appZoneId: ZoneId = ZoneId.systemDefault()
private val fileDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")

fun Instant.toStorageString(): String = toString()

fun String.toInstant(): Instant = Instant.parse(this)

fun LocalDate.toStorageString(): String = toString()

fun String.toLocalDate(): LocalDate = LocalDate.parse(this)

fun Instant.toDisplayDate(): String =
    atZone(appZoneId).toLocalDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy"))

fun Instant.toDisplayDateTime(): String =
    atZone(appZoneId).format(dateTimeFormatter)

fun LocalDate.toDisplayDate(): String =
    format(DateTimeFormatter.ofPattern("dd MMM yyyy"))

fun Instant.toExportFileStamp(): String = atZone(appZoneId).format(fileDateFormatter)
