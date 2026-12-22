package com.kyledenver.productionlab.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Colors.Ground,
    scrimColor = Colors.Pine.copy(alpha = .5f),
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

data class MenuItem(val icon: Int, val title: String, val detail: String, val onClick: () -> Unit)

@Composable
fun MenuSheet(items: List<MenuItem>, onClose: () -> Unit) = Sheet(onClose) {
    Column {
        items.forEachIndexed { index, item ->
            if (index > 0) Line()
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onClose(); item.onClick() }.padding(vertical = 13.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(item.icon, null)
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = Type.Heading)
                    Text(item.detail, style = Type.Small, color = Colors.InkSoft)
                }
                AppIcon(R.drawable.ic_next, null)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, minuteOfDay: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, style = Type.Heading) },
        text = { TimePicker(state) },
        confirmButton = { TextButton({ onPick(state.hour * 60 + state.minute); onClose() }) { Text("Set") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
        containerColor = Colors.Ground,
    )
}

@Composable
fun NumberDialog(title: String, unit: String, initial: Int?, min: Int = 1, onClose: () -> Unit, onSave: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial?.toString().orEmpty()) }
    val value = text.toIntOrNull()?.takeIf { it >= min }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, style = Type.Heading) },
        text = { InputField(text, { text = it }, Modifier.fillMaxWidth(), hint = unit, number = true) },
        confirmButton = { TextButton({ value?.let(onSave); onClose() }, enabled = value != null) { Text("Save") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
        containerColor = Colors.Ground,
    )
}

@Composable
fun ConfirmDialog(title: String, detail: String, confirm: String, onClose: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title, style = Type.Heading) },
    text = { Text(detail, style = Type.Body, color = Colors.InkSoft) },
    confirmButton = { TextButton({ onConfirm(); onClose() }) { Text(confirm) } },
    dismissButton = { TextButton(onClose) { Text("Cancel") } },
    containerColor = Colors.Ground,
)
