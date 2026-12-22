package com.kyledenver.productionlab.ui.crates

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.ProductDay
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.FieldShape
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductPhoto
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Sheet
import com.kyledenver.productionlab.ui.count.CountActions
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.plural
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type

@Composable
fun CratesScreen(day: StationDay, actions: CountActions, onBack: () -> Unit) = Page {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    BackTitle("Crates", "to go", onBack)
    ChocoCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val stack by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.crates_stack))
            LottieAnimation(stack, Modifier.size(120.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("Still needed", style = Type.Small, color = Colors.OnChocoSoft)
                RollingNumber(day.cratesLeft.grouped(), Type.NumberXL, color = Color.White)
                Text("${day.cratesUsed.grouped()} used so far", style = Type.Small, color = Colors.OnChocoSoft)
            }
        }
        if (day.withoutCrateSize > 0) {
            Text("${day.withoutCrateSize.plural("product")} not included, set the crate size below", style = Type.Small, color = Colors.Sun)
        }
    }
    GlassCard(gap = 0.dp) {
        Text("Pieces per crate and crates left", style = Type.Small, color = Colors.InkSoft)
        day.products.forEachIndexed { index, row ->
            if (index > 0) Line()
            CrateRow(row) { editing = row.product.id }
        }
    }
    day.products.firstOrNull { it.product.id == editing }?.let { row ->
        CrateSizeSheet(
            row.product, onClose = { editing = null },
            onUse = { actions.useSize(row, it) }, onRemove = { actions.removeSize(row, it) }, onScreen = { actions.screenSize(row, it) },
        )
    }
}

@Composable
private fun CrateRow(row: ProductDay, onEdit: () -> Unit) =
    ProductRow(row.product.photo, row.product.name, "${row.progress.cratesUsed.grouped()} used") {
        Box(
            Modifier.clip(CircleShape).background(Colors.KhakiPale).clickable(role = Role.Button, onClick = onEdit)
                .heightIn(min = 44.dp).padding(horizontal = 13.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(row.product.crateSize?.let { "${it.grouped()} pcs" } ?: "Set size", style = Type.Small, color = Colors.Ink) }
        Column(Modifier.widthIn(min = 38.dp), horizontalAlignment = Alignment.End) {
            Text((if (row.progress.remaining == 0) 0 else row.progress.cratesLeft)?.grouped() ?: "?", style = Type.NumberM)
            Text("left", style = Type.Small, color = Colors.InkSoft)
        }
    }

@Composable
fun CrateSizeSheet(product: Product, onClose: () -> Unit, onUse: (Int) -> Unit, onRemove: (Int) -> Unit, onScreen: (Int?) -> Unit) = Sheet(onClose) {
    var extra by rememberSaveable { mutableStateOf("") }
    var screen by rememberSaveable { mutableStateOf(product.piecesPerScreen?.toString().orEmpty()) }
    fun add() {
        extra.toIntOrNull()?.takeIf { it > 0 }?.let(onUse)
        extra = ""
    }
    Text("Pieces per crate", style = Type.Heading)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ProductPhoto(product.photo, 52.dp)
        Column {
            Text(product.name, style = Type.Label)
            Text("Save more than one size and switch any time", style = Type.Small, color = Colors.InkSoft)
        }
    }
    product.crateSizes.forEach { size ->
        val on = size == product.crateSize
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).clip(FieldShape).background(Color.White)
                    .border(1.dp, if (on) Colors.Wood else Colors.KhakiPale, FieldShape)
                    .selectable(on, role = Role.RadioButton) { onUse(size) }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${size.grouped()} pcs", Modifier.weight(1f), style = Type.Label)
                if (on) AppIcon(R.drawable.ic_check, "In use")
            }
            LightButton("Remove") { onRemove(size) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        InputField(extra, { extra = it }, Modifier.weight(1f), "Add a size", number = true, onDone = ::add)
        PrimaryButton("Add", enabled = (extra.toIntOrNull() ?: 0) > 0, onClick = ::add)
    }
    Text("Pieces per rack screen from Frying (optional)", style = Type.Small, color = Colors.InkSoft)
    InputField(
        screen, { screen = it; onScreen(it.toIntOrNull()?.takeIf { pieces -> pieces > 0 }) },
        Modifier.fillMaxWidth(), "For example 100", description = "Pieces per rack screen", number = true,
    )
    PrimaryButton("Done", Modifier.fillMaxWidth()) { add(); onClose() }
}
