package com.kyledenver.productionlab.ui.components

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val CardShape = RoundedCornerShape(26.dp)
val HeroShape = RoundedCornerShape(30.dp)
val FieldShape = RoundedCornerShape(16.dp)

private val ChocoBrush = Brush.linearGradient(listOf(Color(0xFF5A3022), Color(0xFF2A130E)))
private val ChocoLightBrush = Brush.linearGradient(listOf(Color(0xFF7A4530), Color(0xFF4A271C)))

/** Scrolling page used by every screen. [bottom] leaves room for the floating menu. */
@Composable
fun Page(bottom: Dp = 112.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().fillMaxHeight().imePadding().verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Title(plain: String, accent: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.FlowRow(
        modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(plain, style = Type.Title)
        Text(accent, style = Type.TitleAccent)
    }
}

@Composable
fun TitleBar(plain: String, accent: String, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Title(plain, accent, Modifier.weight(1f))
        MenuButton(onMenu)
    }
}

@Composable
fun BackTitle(plain: String, accent: String, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.CenterStart,
        ) { AppIcon(R.drawable.ic_back, "Back") }
        Title(plain, accent)
    }
}

@Composable
fun AppIcon(@DrawableRes icon: Int, description: String?, modifier: Modifier = Modifier, tint: Color = Colors.Ink) =
    Icon(painterResource(icon), description, modifier.size(24.dp), tint)

@Composable
fun MenuButton(onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).shadow(6.dp, CircleShape, spotColor = Colors.Wood).clip(CircleShape)
            .background(Color.White).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { AppIcon(R.drawable.ic_more, "Menu") }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().glass(CardShape).padding(18.dp),
    verticalArrangement = Arrangement.spacedBy(gap),
    content = content,
)

@Composable
fun ChocoCard(modifier: Modifier = Modifier, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().shadow(14.dp, HeroShape, spotColor = Colors.Choco).clip(HeroShape).background(ChocoBrush).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(gap),
    content = content,
)

@Composable
private fun Modifier.pressable(enabled: Boolean, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .96f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    return this.scale(scale).clickable(source, null, enabled, role = Role.Button, onClick = onClick)
}

@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    PillButton(text, Colors.Khaki, Colors.Ink, modifier, enabled, onClick)

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    PillButton(text, Colors.Choco, Color.White, modifier, enabled, onClick)

@Composable
fun LightButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    PillButton(text, Color.White, Colors.Ink, modifier, enabled, onClick)

@Composable
private fun PillButton(text: String, fill: Color, ink: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier.pressable(enabled, onClick)
            .shadow(if (enabled) 5.dp else 0.dp, CircleShape, spotColor = Colors.Wood)
            .clip(CircleShape).background(fill.copy(alpha = if (enabled) 1f else .5f))
            .heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.Label, color = ink.copy(alpha = if (enabled) 1f else .6f), textAlign = TextAlign.Center) }
}

/** The large button for the main action on a screen. */
@Composable
fun BigButton(
    title: String,
    detail: String,
    gold: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    val ink = if (gold) Colors.Choco else Color.White
    Row(
        modifier.fillMaxWidth().pressable(true, onClick).shadow(10.dp, shape, spotColor = Colors.Choco).clip(shape)
            .then(if (gold) Modifier.background(Colors.Khaki) else Modifier.background(ChocoLightBrush))
            .heightIn(min = 96.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Type.NumberL, color = ink)
            Text(detail, style = Type.Small, color = if (gold) Colors.Choco else Colors.OnChocoSoft)
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, dot: Boolean = false) = Row(
    modifier.clip(CircleShape).background(Color.White.copy(alpha = .8f)).padding(horizontal = 15.dp, vertical = 9.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (dot) Box(Modifier.size(8.dp).clip(CircleShape).background(Colors.Khaki))
    Text(text, style = Type.Small, color = Colors.Ink)
}

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) Colors.Choco else Color.White, label = "chip")
    Box(
        modifier.clip(CircleShape).background(fill).border(1.dp, if (selected) Colors.Choco else Colors.KhakiPale, CircleShape)
            .selectable(selected, role = Role.Checkbox, onClick = onClick)
            .heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.Small, color = if (selected) Color.White else Colors.Ink) }
}

/** A row of choices where one is on. */
@Composable
fun <T> Segments(options: List<T>, selected: T?, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(CircleShape).background(Colors.Wood.copy(alpha = .12f)).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            val fill by animateColorAsState(if (on) Color.White else Color.Transparent, label = "segment")
            Box(
                Modifier.weight(1f).clip(CircleShape).background(fill)
                    .selectable(on, role = Role.RadioButton) { onSelect(option) }.heightIn(min = 44.dp).padding(8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label(option), style = Type.Small, color = Colors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow), label = "progress")
    Canvas(modifier.fillMaxWidth().height(height).clip(CircleShape)) {
        drawRect(Colors.Wood.copy(alpha = .14f))
        if (shown > 0f) {
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(0xFFB98A3F), Colors.Khaki)),
                size = size.copy(width = (size.width * shown).coerceAtLeast(size.height)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
            )
        }
    }
}

/** Digits roll when the number changes. Screen readers hear the whole number once. */
@Composable
fun RollingNumber(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Colors.Ink) {
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { index, char ->
            // Counted from the right, so 999 to 1,000 rolls the matching places.
            androidx.compose.runtime.key(text.length - index) {
                AnimatedContent(
                    char,
                    transitionSpec = {
                        (slideInVertically(tween(320)) { it } + fadeIn(tween(200))) togetherWith
                            (slideOutVertically(tween(320)) { -it } + fadeOut(tween(200))) using SizeTransform(clip = false)
                    },
                    label = "digit",
                ) { Text(it.toString(), style = style, color = color) }
            }
        }
    }
}

@Composable
fun ProductPhoto(photo: String?, size: Dp, modifier: Modifier = Modifier, round: Boolean = false) {
    val shape = if (round) CircleShape else RoundedCornerShape(size * .3f)
    Box(
        modifier.size(size).shadow(4.dp, shape, spotColor = Colors.Wood).clip(shape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        val context = LocalContext.current
        val builtIn = photo?.takeIf { it.startsWith("res:") }?.let { builtInPhoto(it) }
        when {
            builtIn != null -> Image(painterResource(builtIn), null, Modifier.fillMaxWidth().padding(size * .05f), contentScale = ContentScale.Fit)
            photo?.startsWith("file:") == true -> {
                val bitmap by produceState<ImageBitmap?>(null, photo) {
                    value = withContext(Dispatchers.IO) {
                        BitmapFactory.decodeFile(File(context.filesDir, "photos/" + photo.removePrefix("file:")).path)?.asImageBitmap()
                    }
                }
                bitmap?.let { Image(it, null, Modifier.fillMaxWidth().fillMaxHeight(), contentScale = ContentScale.Crop) } ?: DrawnDonut(size * .62f)
            }
            else -> DrawnDonut(size * .62f)
        }
    }
}

@Composable
private fun builtInPhoto(photo: String): Int? = remember(photo) {
    runCatching { R.drawable::class.java.getField(photo.removePrefix("res:")).getInt(null) }.getOrNull()
}

@Composable
private fun DrawnDonut(size: Dp) = Canvas(Modifier.size(size)) {
    val ring = this.size.minDimension * .32f
    drawCircle(Color(0xFFE8B56A), (this.size.minDimension - ring) / 2, style = Stroke(ring))
    drawCircle(Color(0xFFF6D49A), (this.size.minDimension - ring) / 2, center - Offset(0f, ring * .1f), style = Stroke(ring * .5f))
}

@Composable
fun Line(color: Color = Colors.Wood.copy(alpha = .16f)) = Box(Modifier.fillMaxWidth().height(1.dp).background(color))

/** One product line: photo, name, small detail and whatever belongs on the right. */
@Composable
fun ProductRow(
    photo: String?,
    name: String,
    detail: String?,
    modifier: Modifier = Modifier,
    below: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit,
) = Row(
    modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    ProductPhoto(photo, 52.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(name, style = Type.Label)
        if (detail != null) Text(detail, style = Type.Small, color = Colors.InkSoft)
        below?.invoke()
    }
    trailing()
}

@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, onChoco: Boolean = false, valueColor: Color? = null) = Row(
    modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = Type.Body, color = if (onChoco) Colors.OnChocoSoft else Colors.InkSoft)
    Text(value, style = Type.Label, color = valueColor ?: if (onChoco) Color.White else Colors.Ink)
}

@Composable
fun InputField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String = "",
    description: String = hint,
    number: Boolean = false,
    align: TextAlign = TextAlign.Start,
    last: Boolean = true,
    onDone: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = { text -> onChange(if (number) text.filter(Char::isDigit).take(6) else text.take(60)) },
        modifier = modifier.semantics { contentDescription = description },
        singleLine = true,
        textStyle = Type.Label.copy(textAlign = align),
        visualTransformation = if (number) Thousands else VisualTransformation.None,
        cursorBrush = SolidColor(Colors.Wood),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            keyboardType = if (number) KeyboardType.Number else KeyboardType.Text,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone(); defaultKeyboardAction(ImeAction.Done) }) else KeyboardActions.Default,
        decorationBox = { field ->
            Box(
                Modifier.clip(FieldShape).background(Color.White).border(1.dp, Colors.Wood, FieldShape)
                    .defaultMinSize(minHeight = 50.dp).padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = if (align == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(hint, style = Type.Label, color = Colors.InkSoft, maxLines = 1)
                field()
            }
        },
    )
}

/** Shows 6000 as 6,000 while the field itself keeps only the digits. Fields hold at most six of them. */
private val Thousands = VisualTransformation { text ->
    val comma = text.length - 3
    if (comma <= 0) {
        TransformedText(text, OffsetMapping.Identity)
    } else {
        TransformedText(
            AnnotatedString(text.text.take(comma) + "," + text.text.drop(comma)),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = if (offset <= comma) offset else offset + 1
                override fun transformedToOriginal(offset: Int) = if (offset <= comma) offset else offset - 1
            },
        )
    }
}

/** Looks like a field, opens something when tapped. */
@Composable
fun TapField(label: String?, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Column(
    modifier.clip(FieldShape).background(Color.White).border(1.dp, Colors.Wood, FieldShape)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.Center,
) {
    if (label != null) Text(label, style = Type.Small, color = Colors.InkSoft)
    Text(value, style = Type.Label)
}

data class Tab(val label: String, @param:DrawableRes val icon: Int)

val Tabs = listOf(
    Tab("Today", R.drawable.ic_today),
    Tab("Count", R.drawable.ic_count),
    Tab("Forecast", R.drawable.ic_forecast),
    Tab("Crates", R.drawable.ic_crates),
    Tab("Partial", R.drawable.ic_partial),
)

/** The floating menu. The white bubble slides to the open tab. */
@Composable
fun BoxScope.FloatingMenu(selected: Int, onSelect: (Int) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)
            .fillMaxWidth().height(72.dp).shadow(16.dp, CircleShape, spotColor = Colors.Choco).clip(CircleShape)
            .background(ChocoBrush).padding(6.dp),
    ) {
        val slot = maxWidth / Tabs.size
        val place by androidx.compose.animation.core.animateDpAsState(
            slot * selected, spring(dampingRatio = .72f, stiffness = Spring.StiffnessMediumLow), label = "bubble",
        )
        Box(Modifier.padding(start = place.coerceIn(0.dp, maxWidth - slot)).width(slot).fillMaxHeight().clip(CircleShape).background(Colors.Cream))
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            Tabs.forEachIndexed { index, tab ->
                val ink by animateColorAsState(if (index == selected) Colors.Ink else Colors.OnChocoSoft, label = "tab")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(index == selected, role = Role.Tab) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    AppIcon(tab.icon, null, tint = ink)
                    Text(tab.label, style = Type.Small.copy(fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp)), color = ink, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun EmptyNote(title: String, detail: String, button: String? = null, onClick: () -> Unit = {}) = GlassCard {
    Text(title, style = Type.Heading)
    Text(detail, style = Type.Body, color = Colors.InkSoft)
    if (button != null) {
        Spacer(Modifier.height(2.dp))
        PrimaryButton(button, Modifier.fillMaxWidth(), onClick = onClick)
    }
}
