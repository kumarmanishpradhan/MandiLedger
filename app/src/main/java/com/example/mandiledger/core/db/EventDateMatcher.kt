package com.example.mandiledger.core.db

import java.time.LocalDate

fun EventEntity.occursOn(epochDay: Int): Boolean {
    val target = LocalDate.ofEpochDay(epochDay.toLong())
    val eventDate = LocalDate.ofEpochDay(date.toLong())
    return if (repeatsYearly) {
        target.month == eventDate.month && target.dayOfMonth == eventDate.dayOfMonth
    } else {
        date == epochDay
    }
}

fun List<EventEntity>.onDate(epochDay: Int): List<EventEntity> =
    filter { it.occursOn(epochDay) }
