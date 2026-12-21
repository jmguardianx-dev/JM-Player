package com.music.bitchord.jmplayer

import androidx.compose.foundation.horizontalScroll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.GROUP_INSET
import com.music.bitchord.ui.screens.GroupShape
import kotlinx.coroutines.delay

/**
 * The look JM Player's library tools share, after Apple Music's: a large
 * title that shrinks into the bar as the page scrolls, inset grouped cards
 * (BitChord's own Settings cards), artwork on every song row, coloured glyph
 * tiles, and numbers and rings that count up as the page opens.
 */
internal object JmTint {
    val Red = Color(0xFFFF3B30)
    val Orange = Color(0xFFFF9500)
    val Yellow = Color(0xFFFFCC00)
    val Green = Color(0xFF34C759)
    val Teal = Color(0xFF30B0C7)
    val Blue = Color(0xFF007AFF)
    val Indigo = Color(0xFF5856D6)
    val Purple = Color(0xFFAF52DE)
    val Pink = Color(0xFFFF2D55)
    val Gray = Color(0xFF8E8E93)
}

private val NoBottomBar: @Composable () -> Unit = {}

/**
 * A full-screen page: back chevron and actions in the bar, a large title as
 * the first row of the list that hands over to a small one in the bar once
 * it scrolls away. Hosted inline inside [JmPages] so the floating mini-player
 * and bottom tabs stay visible.
 */
@Composable
internal fun JmPage(
    title: String,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = NoBottomBar,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    // Pushed in from the right and back out, as a page in a navigation stack.
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val back: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch { enter.animateTo(0f, tween(220, easing = FastOutSlowInEasing)); onClose() }
        }
    }
    JmPages.Host(onClose = onClose, onDismiss = back) { inDialog ->
        if (!inDialog) BackHandler(enabled = true) { back() }
        val bottomInset = JmPages.bottomInset(inDialog)
        val hasBottomBar = bottomBar !== NoBottomBar
        Surface(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = (1f - enter.value) * size.width * 0.32f
                    alpha = enter.value
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ) {
                val collapsed by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 60 } }
                val barTitle by animateFloatAsState(if (collapsed) 1f else 0f, tween(180), label = "bar title")
                Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back) {
                        Icon(SfIcons.ArrowBack, contentDescription = stringResource(R.string.jm_tools_back), tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).graphicsLayer { alpha = barTitle; translationY = (1 - barTitle) * 12f },
                    )
                    actions()
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), state = state) {
                    item(key = "jm-large-title") {
                        // Settings' own large title (SettingsPageTitle), so these pages read as part of it.
                        Text(
                            title,
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp)
                                .graphicsLayer { alpha = 1f - barTitle * 0.9f },
                        )
                    }
                    content()
                    item(key = "jm-bottom-space") {
                        Spacer(Modifier.height(if (hasBottomBar) 28.dp else bottomInset + 28.dp))
                    }
                }
                if (hasBottomBar) {
                    Box(Modifier.fillMaxWidth().padding(bottom = bottomInset)) {
                        bottomBar()
                    }
                }
            }
        }
    }
}

/** Fades and lifts a row in as the page opens, one after another; rows further down just appear. */
@Composable
internal fun Modifier.jmAppear(index: Int): Modifier {
    if (index > 14) return this
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * 40L)
        shown.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }
    return graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 28.dp.toPx() }
}

/** An inset rounded card, BitChord's Settings card without its header spacing. */
@Composable
internal fun JmCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = GROUP_INSET).clip(GroupShape).background(MaterialTheme.colorScheme.surfaceVariant),
    ) { content() }
}

/** The small grey uppercase header above a card. */
@Composable
internal fun JmHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET, top = 26.dp, bottom = 8.dp),
    )
}

@Composable
internal fun JmFooter(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET + 4.dp, top = 8.dp),
    )
}

/**
 * A row's glyph, drawn as Settings draws its rows' (SettingsRow): plain, in the
 * text colour, 22 dp. [color] is kept for the callers but no longer tints a
 * tile; the row's own text says whether something needs attention.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun JmIconTile(icon: ImageVector, color: Color, size: Dp = 22.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
    }
}

/** A number that counts up to [value]. */
@Composable
internal fun JmCount(value: Int, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified, fontWeight: FontWeight? = null) {
    val shown by animateIntAsState(value, tween(900, easing = FastOutSlowInEasing), label = "count")
    Text("%,d".format(shown), style = style, color = color, fontWeight = fontWeight)
}

/** A ring that fills to [fraction] (0 to 1). */
@Composable
internal fun JmRing(fraction: Float, color: Color, modifier: Modifier = Modifier, stroke: Dp = 10.dp) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(fraction) { shown.animateTo(fraction.coerceIn(0f, 1f), tween(1100, easing = FastOutSlowInEasing)) }
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Canvas(modifier) {
        val w = stroke.toPx()
        val inset = w / 2
        val arc = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
        drawArc(track, -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
        drawArc(color, -90f, 360f * shown.value, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** A song's cover, rounded, with a note when there is none. */
@Composable
internal fun JmArt(url: String?, size: Dp = 48.dp, corner: Dp = 6.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(SfIcons.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(size * 0.42f))
        if (url != null) {
            AsyncImage(model = url.artworkAt(CARD_ART_PX), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** A small tinted label: FLAC, 24-bit, Best copy. */
@Composable
internal fun JmPill(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, strong: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Medium,
        color = if (strong) Color.White else color,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(if (strong) color else color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Settings' own sliding pill switcher (SegmentedControl), inset like a card. */
@Composable
internal fun JmSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    com.music.bitchord.ui.screens.SegmentedControl(
        options = options,
        selectedIndex = selected,
        onSelect = onSelect,
        modifier = modifier.fillMaxWidth().padding(horizontal = GROUP_INSET),
    )
}

/**
 * A row of tabs that scrolls sideways, for pages with more tabs than fit in
 * [JmSegmented]: the chosen one filled, the rest outlined.
 */
@Composable
internal fun JmTabStrip(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val scroll = androidx.compose.foundation.rememberScrollState()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = GROUP_INSET, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.height(32.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onSelect(i) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** The rounded grey search field under a large title. */
@Composable
internal fun JmSearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET, vertical = 8.dp).height(38.dp).clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A thin divider inset to where a row's text starts. */
@Composable
internal fun JmDivider(start: Dp) {
    Box(Modifier.fillMaxWidth().padding(start = start).height(0.5.dp).background(MaterialTheme.colorScheme.outline))
}
