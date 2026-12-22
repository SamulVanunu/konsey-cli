package io.github.samulvanunu.konsey.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyFonts

// ---------- Yazı stilleri ----------

object KType {
    val title: TextStyle @Composable get() = TextStyle(fontFamily = KonseyFonts.display, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 2.sp, color = K.c.bright)
    val screenTitle: TextStyle @Composable get() = TextStyle(fontFamily = KonseyFonts.display, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.5.sp, color = K.c.bright)
    val section: TextStyle @Composable get() = TextStyle(fontFamily = KonseyFonts.display, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp, color = K.c.bright)
    val body: TextStyle @Composable get() = TextStyle(fontFamily = KonseyFonts.body, fontSize = 14.sp, color = K.c.bright)
    val bodyMuted: TextStyle @Composable get() = TextStyle(fontFamily = KonseyFonts.body, fontSize = 12.sp, color = K.c.muted)
    val mono: TextStyle @Composable get() = TextStyle(fontFamily = KonseyFonts.mono, fontSize = 11.sp, color = K.c.muted)
    val label: TextStyle @Composable get() = TextStyle(fontFamily = KonseyFonts.mono, fontSize = 11.sp, letterSpacing = 1.sp, color = K.c.muted)
}

@Composable
fun MonoLabel(text: String, modifier: Modifier = Modifier, color: Color = K.c.muted) {
    Text(text, modifier = modifier, style = KType.label.copy(color = color))
}

// ---------- Butonlar ----------

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    height: Dp = 50.dp,
) {
    val c = K.c
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) c.accent else c.surface2)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (enabled) c.onAccent else c.muted
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        // Dar düğmede yazı kesilmesin: sığana kadar küçülür
        var fontSp by remember(text) { mutableFloatStateOf(15f) }
        Text(
            text,
            style = TextStyle(fontFamily = KonseyFonts.display, fontWeight = FontWeight.Bold, fontSize = fontSp.sp, letterSpacing = (fontSp / 15f).sp, color = fg),
            maxLines = 1,
            softWrap = false,
            onTextLayout = { if (it.didOverflowWidth && fontSp > 9f) fontSp -= 1f },
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(trailingIcon, null, tint = fg, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = K.c.text,
    icon: ImageVector? = null,
    height: Dp = 46.dp,
    subText: String? = null,
) {
    val c = K.c
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = KType.body.copy(color = color), maxLines = 1)
            if (subText != null) Text(subText, style = KType.bodyMuted.copy(fontSize = 11.sp))
        }
    }
}

@Composable
fun SquareIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    background: Color = K.c.surface,
    borderColor: Color? = K.c.surface2,
    tint: Color = K.c.text,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

// ---------- Seçim elemanları ----------

@Composable
fun KSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val c = K.c
    Box(
        modifier = modifier
            .size(width = 46.dp, height = 28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (checked) c.accent else c.border)
            .then(
                if (onCheckedChange != null) Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
                else Modifier
            )
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (checked) Color.White else c.muted)
        )
    }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    showDivider: Boolean = true,
    extra: (@Composable () -> Unit)? = null,
) {
    val c = K.c
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = KType.body)
                if (subtitle != null) Text(subtitle, style = KType.bodyMuted.copy(fontSize = 11.sp), modifier = Modifier.padding(top = 2.dp))
                if (extra != null) Box(Modifier.padding(top = 6.dp)) { extra() }
            }
            Spacer(Modifier.width(12.dp))
            KSwitch(checked, null)
        }
        if (showDivider) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
    }
}

@Composable
fun RadioRow(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val c = K.c
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) c.accentSoft else c.surface)
            .border(1.dp, if (selected) c.accent else c.surface2, RoundedCornerShape(12.dp))
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(if (selected) 5.dp else 1.5.dp, if (selected) c.accentText else c.faint, CircleShape)
        )
        content()
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 36.dp) {
    val c = K.c
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(if (selected) c.accentSoft else Color.Transparent)
            .border(1.dp, if (selected) c.accent else c.border, RoundedCornerShape(height / 2))
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = KType.body.copy(fontSize = 13.sp, color = if (selected) c.bright else c.text))
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    val c = K.c
    Text(
        text,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.chipBg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = KType.mono.copy(color = c.error),
    )
}

// ---------- Kartlar ----------

@Composable
fun Card(
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    padding: Dp = 14.dp,
    content: @Composable () -> Unit,
) {
    val c = K.c
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .then(if (border != null) Modifier.border(border, RoundedCornerShape(14.dp)) else Modifier)
            .padding(padding)
    ) { content() }
}

@Composable
fun Thumb(url: String?, width: Dp, height: Dp, modifier: Modifier = Modifier, fallbackIcon: ImageVector? = null) {
    val c = K.c
    Box(
        modifier = modifier
            .size(width, height)
            .clip(RoundedCornerShape(8.dp))
            .background(c.surface2),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(width, height))
        } else if (fallbackIcon != null) {
            Icon(fallbackIcon, null, tint = c.muted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun MediaRow(
    title: String,
    meta: String,
    thumbnail: String?,
    metaColor: Color = K.c.muted,
    fallbackIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = K.c
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = if (trailing != null) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Thumb(thumbnail, 64.dp, 40.dp, fallbackIcon = fallbackIcon)
        Column(Modifier.weight(1f)) {
            Text(title, style = KType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, style = KType.mono.copy(color = metaColor), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
        trailing?.invoke()
    }
}

// ---------- İlerleme ----------

@Composable
fun KProgressBar(percent: Float, indeterminate: Boolean = false, modifier: Modifier = Modifier) {
    val c = K.c
    val shift by rememberInfiniteTransition(label = "stripes").animateFloat(
        initialValue = 0f, targetValue = 20f,
        animationSpec = infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Restart),
        label = "shift",
    )
    Canvas(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(c.border)
    ) {
        if (indeterminate) {
            drawRect(c.accent)
            val stripe = 10.dp.toPx()
            var x = -size.height * 2 + shift.dp.toPx()
            while (x < size.width + size.height) {
                drawLine(
                    color = Color.Black.copy(alpha = 0.3f),
                    start = Offset(x, size.height),
                    end = Offset(x + size.height, 0f),
                    strokeWidth = stripe / 2,
                )
                x += stripe * 2
            }
        } else {
            drawRect(c.accentText, size = size.copy(width = size.width * (percent / 100f).coerceIn(0f, 1f)))
        }
    }
}

// ---------- Üst ve alt çubuklar ----------

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val c = K.c
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(KIcons.Back, "Geri", tint = c.text, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(8.dp))
        Text(title, style = KType.screenTitle, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.invoke()
    }
}

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Ana sayfa", KIcons.Home),
    DOWNLOADS("downloads", "İndirmeler", KIcons.Download),
    LIBRARY("library", "Kitaplık", KIcons.Library),
    HISTORY("history", "Geçmiş", KIcons.Clock),
    SETTINGS("settings", "Ayarlar", KIcons.Sliders),
}

@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit, badge: Int = 0) {
    val c = K.c
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bar)
                .navigationBarsPadding()
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
        ) {
            Tab.entries.forEach { t ->
                val selected = t == current
                val color = if (selected) c.accentText else c.muted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .selectable(selected, role = Role.Tab) { onSelect(t) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box {
                        Icon(t.icon, null, tint = color, modifier = Modifier.size(22.dp))
                        if (t == Tab.DOWNLOADS && badge > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(start = 14.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(c.accentText)
                            )
                        }
                    }
                    Text(t.label, style = KType.body.copy(fontSize = 11.sp, color = color))
                }
            }
        }
    }
}
