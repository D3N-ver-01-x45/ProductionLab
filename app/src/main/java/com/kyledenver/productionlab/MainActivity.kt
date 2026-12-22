package com.kyledenver.productionlab

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.AppSettings
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.ShiftRepository
import com.kyledenver.productionlab.navigation.MainNavigation
import com.kyledenver.productionlab.ui.lock.AppLock
import com.kyledenver.productionlab.ui.lock.LockScreen
import com.kyledenver.productionlab.ui.lock.PhoneLock
import com.kyledenver.productionlab.ui.theme.ProductionLabTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StartState(val settings: AppSettings, val timedInAt: Long?)

@HiltViewModel
class MainViewModel @Inject constructor(val settings: SettingsRepository, val lock: AppLock, shifts: ShiftRepository) : ViewModel() {
    val start: StateFlow<StartState?> = combine(settings.settings, shifts.shifts) { settings, all ->
        StartState(settings, all.firstOrNull { it.timeOut == null }?.timeIn)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

// FragmentActivity because the phone's unlock prompt needs one.
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val model: MainViewModel by viewModels()
    private val hasPhoneLock = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        splash.setKeepOnScreenCondition { model.start.value == null }

        lifecycleScope.launch {
            model.settings.settings.collect {
                // Keeps the numbers out of the recent apps picture while the lock is on.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!it.lockEnabled)
            }
        }
        setContent {
            ProductionLabTheme {
                val start by model.start.collectAsStateWithLifecycle()
                val locked by model.lock.locked.collectAsStateWithLifecycle()
                // Screens leave the composition while locked, sheets included, and come back as they were.
                val screens = rememberSaveableStateHolder()
                start?.let { state ->
                    if (locked && state.settings.lockEnabled) {
                        LockScreen(
                            hasPhoneLock = hasPhoneLock.value,
                            onUnlock = ::askToUnlock,
                            onSetUpLock = { PhoneLock.openSettings(this) },
                            onContinueWithout = model.lock::unlock,
                        )
                    } else {
                        screens.SaveableStateProvider("main") {
                            MainNavigation(state.timedInAt, state.settings.storeNotes, ::switchLock)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        hasPhoneLock.value = PhoneLock.isSet(this)
        model.lock.returned((model.start.value?.settings ?: AppSettings()).relockMinutes)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            // Asked once per lock. Asking on every resume would reopen the prompt each time it is cancelled.
            val enabled = model.settings.settings.first().lockEnabled
            if (enabled && hasPhoneLock.value && model.lock.shouldAsk()) askToUnlock()
        }
    }

    override fun onStop() {
        super.onStop()
        model.lock.left()
    }

    private fun askToUnlock() = PhoneLock.ask(this, "Unlock Production Lab") { model.lock.unlock() }

    /** Turning the lock off needs the same unlock, so nobody else can switch it off. */
    private fun switchLock(on: Boolean, apply: () -> Unit) {
        if (on || !hasPhoneLock.value) apply() else PhoneLock.ask(this, "Turn off the app lock", apply)
    }
}
