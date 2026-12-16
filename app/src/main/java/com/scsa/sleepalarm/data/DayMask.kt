package com.scsa.sleepalarm.data

import java.time.DayOfWeek

// 요일 집합 ↔ DB 비트마스크. 월=1, 화=2, 수=4 … 일=64 (PRD 6절)

fun DayOfWeek.bit(): Int = 1 shl (value - 1)

fun Set<DayOfWeek>.toDayMask(): Int = fold(0) { mask, day -> mask or day.bit() }

fun Int.toDays(): Set<DayOfWeek> = DayOfWeek.entries.filterTo(mutableSetOf()) { this and it.bit() != 0 }
