package com.kyledenver.productionlab.ui.lock

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Remembers whether the app is unlocked. It starts locked and locks again after enough time away. */
@Singleton
class AppLock @Inject constructor() {
    private val _locked = MutableStateFlow(true)
    val locked = _locked.asStateFlow()
    private var leftAt: Long? = null
    private var asked = false

    /** True the first time only, until the app locks again. */
    fun shouldAsk(): Boolean = (_locked.value && !asked).also { if (it) asked = true }

    fun unlock() { _locked.value = false }

    fun left() { leftAt = SystemClock.elapsedRealtime() }

    fun returned(relockMinutes: Int) {
        val away = leftAt?.let { SystemClock.elapsedRealtime() - it } ?: return
        leftAt = null
        if (away >= relockMinutes * 60_000L) {
            _locked.value = true
            asked = false
        }
    }
}

/** The phone's own fingerprint, face, PIN, pattern or password. The app never sees or stores it. */
object PhoneLock {
    // On Android 9 and 10 only the "weak" class may be combined with the phone's PIN or pattern.
    private const val ALLOWED = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** A fingerprint or face always needs a PIN, pattern or password behind it, so this covers them all. */
    fun isSet(context: Context): Boolean =
        ContextCompat.getSystemService(context, KeyguardManager::class.java)?.isDeviceSecure == true

    fun ask(activity: FragmentActivity, title: String, onSuccess: () -> Unit) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        }
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(ALLOWED).build(),
        )
    }

    fun openSettings(context: Context) = context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
}

@Composable
fun LockScreen(hasPhoneLock: Boolean, onUnlock: () -> Unit, onSetUpLock: () -> Unit, onContinueWithout: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF0B594A), Color(0xFF032A23)))),
    ) {
        Column(Modifier.align(Alignment.Center).padding(bottom = 180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.ic_donut), null, Modifier.size(210.dp))
            Text("Production Lab", style = Type.NumberL, color = Color.White)
            Text("by Kyle Denver", style = Type.TitleAccent, color = Colors.Mint)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).widthIn(max = 480.dp).fillMaxWidth()
                .clip(RoundedCornerShape(32.dp)).background(Colors.Ground).padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(R.drawable.ic_lock, null, Modifier.size(36.dp))
            if (hasPhoneLock) {
                Text("Unlock Production Lab", style = Type.Heading)
                Text(
                    "Use your phone's own fingerprint, PIN, pattern or password. There is no new password to remember.",
                    style = Type.Body, color = Colors.InkSoft, textAlign = TextAlign.Center,
                )
                PrimaryButton("Unlock", Modifier.fillMaxWidth(), onClick = onUnlock)
            } else {
                Text("Your phone has no lock yet", style = Type.Heading)
                Text(
                    "Set a PIN, pattern or fingerprint on your phone to keep your counts and hours private.",
                    style = Type.Body, color = Colors.InkSoft, textAlign = TextAlign.Center,
                )
                PrimaryButton("Set a phone lock", Modifier.fillMaxWidth(), onClick = onSetUpLock)
                LightButton("Continue without a lock", Modifier.fillMaxWidth(), onClick = onContinueWithout)
            }
        }
    }
}
