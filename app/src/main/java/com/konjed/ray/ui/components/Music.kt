package com.konjed.ray.ui.components

import android.content.Context
import android.media.AudioManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/**
 * True while any app is playing media (music, but also a video or a game: Android can't reliably tell them apart).
 * Needs no permission.
 */
@Composable
fun rememberMusicPlaying(): Boolean {
    val audio = LocalContext.current.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    var playing by remember { mutableStateOf(audio?.isMusicActive == true) }
    LaunchedEffect(audio) { while (true) { delay(1_500); playing = audio?.isMusicActive == true } }
    return playing
}
