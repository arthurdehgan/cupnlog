package app.cupnlog.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * The session shell: owns everything about a live session that must survive
 * screen switches (LiveSession, Settings, later Ratings / share screens).
 *
 * It is composed for as long as a live session exists, independent of which
 * session screen is on top, so:
 *  - the screen stays on,
 *  - timer-driven step chimes and vibration are played (skipped steps stay silent),
 *  - the Done save happens in the ViewModel's ticker, not from any screen.
 *
 * The chime/vibration/keep-screen-on mechanics are platform services
 * ([rememberStepEffects], [PlatformKeepScreenOn]); the trigger logic is common.
 */
@Composable
fun SessionShell(vm: CuppingViewModel) {
    val live by vm.live.collectAsState()
    if (live == null) return

    // A cupping timer must stay visible: keep the screen on during the session.
    PlatformKeepScreenOn()

    // A soft chime and/or vibration whenever the timer advances to the next step.
    // The ViewModel only emits for timer-driven advances, so "Skip step" stays silent.
    val effects = rememberStepEffects()
    DisposableEffect(effects) {
        onDispose { effects.dispose() }
    }
    val soundOn by vm.soundOn.collectAsState()
    val vibrateOn by vm.vibrateOn.collectAsState()
    val currentSoundOn = rememberUpdatedState(soundOn)
    val currentVibrateOn = rememberUpdatedState(vibrateOn)
    LaunchedEffect(effects) {
        vm.stepChimes.collect {
            if (currentSoundOn.value) effects.playChime()
            if (currentVibrateOn.value) effects.vibrate()
        }
    }
}
