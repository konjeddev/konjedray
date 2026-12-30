package com.konjed.ray.ui.components

import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.Month

/** What the big Konjed is doing. */
enum class Scene { Day, Night, Morning, Music, Nowruz, NewYear }

/** 20 March until 2 April. */
fun isNowruz(now: LocalDateTime) =
    (now.month == Month.MARCH && now.dayOfMonth >= 20) || (now.month == Month.APRIL && now.dayOfMonth <= 2)

/** 31 December and 1 January. */
fun isNewYear(now: LocalDateTime) =
    (now.month == Month.DECEMBER && now.dayOfMonth == 31) || (now.month == Month.JANUARY && now.dayOfMonth == 1)

/** 9 pm to 6 am. */
fun isNight(now: LocalDateTime) = now.hour >= 21 || now.hour < 6

/** 6 am to 9 am. */
fun isMorning(now: LocalDateTime) = now.hour in 6..8

fun bigScene(now: LocalDateTime, music: Boolean): Scene = when {
    isNewYear(now) -> Scene.NewYear
    isNowruz(now) -> Scene.Nowruz
    isNight(now) -> Scene.Night   // he's asleep: no headphones
    music -> Scene.Music
    isMorning(now) -> Scene.Morning
    else -> Scene.Day
}

/**
 * The pose of the small logo. What's happening right now comes first (connecting, a problem, a speed test, the
 * few seconds of celebration after connecting), then the calendar, then sleep, music, the morning and the connection.
 * @param connectedMs how long the VPN has been connected, or null when it isn't
 */
fun logoMood(now: LocalDateTime, connecting: Boolean, trouble: Boolean, speedTest: Boolean, connectedMs: Long?, music: Boolean): BirdMood = when {
    connecting -> BirdMood.Busy
    trouble -> BirdMood.Trouble
    speedTest -> BirdMood.Flying
    connectedMs != null && connectedMs < 6_000 -> BirdMood.Happy
    isNewYear(now) || isNowruz(now) -> BirdMood.Party
    isNight(now) -> BirdMood.Sleep
    music -> BirdMood.Chill
    isMorning(now) -> BirdMood.Morning
    connectedMs == null -> BirdMood.Idle
    else -> BirdMood.Happy
}

/** The phone's clock, looked at again every [everyMs]. */
@Composable
fun rememberNow(everyMs: Long = 2_000): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(everyMs) { while (true) { delay(everyMs); now = LocalDateTime.now() } }
    return now
}
