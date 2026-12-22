package com.kyledenver.productionlab.ui.manage

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.BuildConfig
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.AppSettings
import com.kyledenver.productionlab.data.BackupRepository
import com.kyledenver.productionlab.data.NotABackupException
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.ui.asDate
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.at
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.ConfirmDialog
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InfoRow
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.Segments
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LockBackupState(val settings: AppSettings, val message: String?)

@HiltViewModel
class LockBackupViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val backup: BackupRepository,
) : ViewModel() {
    private val message = MutableStateFlow<String?>(null)
    val state: StateFlow<LockBackupState?> = combine(settings.settings, message, ::LockBackupState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun lock(on: Boolean) = viewModelScope.launch { settings.setLockEnabled(on) }
    fun relock(minutes: Int) = viewModelScope.launch { settings.setRelockMinutes(minutes) }

    fun save(uri: Uri) = report("Backup saved.", "The backup could not be saved there. Try another place.") {
        backup.save(context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException())
    }

    fun restore(uri: Uri) = report("Everything in the backup is back.", "The backup could not be restored. Nothing was changed.") {
        backup.restore(context.contentResolver.openInputStream(uri) ?: throw IOException())
    }

    private fun report(success: String, failure: String, work: suspend () -> Unit) = viewModelScope.launch {
        message.value = try {
            work()
            success
        } catch (e: CancellationException) {
            throw e
        } catch (_: NotABackupException) {
            "That file is not a Production Lab backup. Nothing was changed."
        } catch (_: Exception) {
            failure
        }
    }
}

@Composable
fun LockBackupScreen(
    state: LockBackupState, now: Long, onBack: () -> Unit, onLock: (Boolean) -> Unit, onRelock: (Int) -> Unit,
    onSave: (Uri) -> Unit, onRestore: (Uri) -> Unit,
) = Page(bottom = 24.dp) {
    var restoreFrom by rememberSaveable { mutableStateOf<Uri?>(null) }
    val create = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(onSave) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { restoreFrom = it }

    BackTitle("Lock and", "backup", onBack)
    GlassCard(gap = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(R.drawable.ic_lock, null)
            Column(Modifier.weight(1f)) {
                Text("Use my phone's lock", style = Type.Heading)
                Text("Fingerprint, PIN, pattern or password", style = Type.Small, color = Colors.InkSoft)
            }
            Switch(
                state.settings.lockEnabled, onLock, Modifier.semantics { contentDescription = "Use my phone's lock" },
                colors = SwitchDefaults.colors(checkedTrackColor = Colors.MintDeep),
            )
        }
        if (state.settings.lockEnabled) {
            Text("Ask again after this long away", style = Type.Small, color = Colors.InkSoft)
            Segments(listOf(1, 5, 15, 60), state.settings.relockMinutes, { "$it min" }, onSelect = onRelock)
        }
    }
    GlassCard(gap = 12.dp) {
        Text("Backup file", style = Type.Heading)
        Text(
            "Counts, setup and daily log in one file. You choose where it goes, and anyone who has the file can read it.",
            style = Type.Small, color = Colors.InkSoft,
        )
        InfoRow("Last backup", state.settings.lastBackupAt?.let { "${it.asDate()}, ${it.asTime()}" } ?: "None yet")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LightButton("Restore", Modifier.weight(1f)) { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
            PrimaryButton("Save backup", Modifier.weight(1f)) { create.launch("production-lab-${now.at().toLocalDate()}.json") }
        }
        state.message?.let { Text(it, style = Type.Label, color = Colors.MintDeep) }
    }
    GlassCard(gap = 6.dp) {
        Text("Stays on this phone", style = Type.Heading)
        Text("No account and no internet needed. Counts and hours are saved inside the app.", style = Type.Small, color = Colors.InkSoft)
        Text("Version ${BuildConfig.VERSION_NAME}", style = Type.Small, color = Colors.InkSoft)
    }
    restoreFrom?.let { uri ->
        ConfirmDialog(
            "Replace what is in the app?", "The backup takes the place of all counts, products, stores and hours saved here now.",
            "Replace", { restoreFrom = null },
        ) { onRestore(uri) }
    }
}
