package com.saydlawy.sahab.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.saydlawy.sahab.ui.components.SahabIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.LocalDisplayMode
import com.saydlawy.sahab.ui.LocalTabNavigator
import com.saydlawy.sahab.ui.LocalWindowInfo
import com.saydlawy.sahab.ui.Routes
import com.saydlawy.sahab.ui.home.components.CompactTopBarInfo
import com.saydlawy.sahab.ui.theme.Palette
import com.saydlawy.sahab.ui.theme.LocalThemeCustomization
import com.saydlawy.sahab.ui.theme.LocalThemePreferences
import com.saydlawy.sahab.ui.theme.isVisible
import com.saydlawy.sahab.util.Ar
import com.saydlawy.sahab.util.formatNowMillis
import kotlinx.coroutines.delay
import java.util.Locale

internal data class NavTabItem(val route: String, val label: String, val icon: ImageVector)

internal val NavTabs = listOf(
    NavTabItem(Routes.HOME, Ar.home, Ic.FolderGrid),
    NavTabItem(Routes.LIVE, "البث المباشر", Ic.Tv),
    NavTabItem(Routes.MOVIES, "الأفلام", Ic.Movie),
    NavTabItem(Routes.SERIES, "المسلسلات", Ic.Series),
    NavTabItem(Routes.FAVORITES, Ar.favorites, Ic.Heart),
    NavTabItem(Routes.INSTANT_WATCH, "فورية", Ic.Play),
)

/** The rounded-square gradient tile with the Sahab cloud + play symbol. */
@Composable
fun BrandLogo(
    size: Dp = 44.dp,
    bright: Boolean = false,
    icon: ImageVector = Ic.Cloud,
) {
    val shape = RoundedCornerShape(size * 0.28f)
    val isTv = com.saydlawy.sahab.ui.LocalIsTv.current
    Box(
        modifier = Modifier
            .size(size)
            .then(
                if (!isTv) {
                    Modifier.shadow(12.dp, shape, ambientColor = Palette.Royal, spotColor = Palette.FocusCyan)
                } else Modifier,
            )
            .clip(shape)
            .background(
                if (bright) {
                    Palette.LogoBright
                } else {
                    Brush.linearGradient(
                        colors = listOf(Palette.Royal, Palette.FocusCyan, Palette.Royal.copy(alpha = 0.85f)),
                        start = Offset.Zero,
                        end = Offset(120f, 120f),
                    )
                },
            )
            .border(1.dp, Color.White.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon == Ic.Cloud) {
            Canvas(modifier = Modifier.size(size * 0.68f)) {
                val w = this.size.width
                val h = this.size.height
                val cloud = Path().apply {
                    moveTo(w * 0.25f, h * 0.72f)
                    lineTo(w * 0.76f, h * 0.72f)
                    cubicTo(w * 0.90f, h * 0.72f, w * 0.94f, h * 0.50f, w * 0.80f, h * 0.46f)
                    cubicTo(w * 0.78f, h * 0.26f, w * 0.52f, h * 0.22f, w * 0.44f, h * 0.38f)
                    cubicTo(w * 0.30f, h * 0.36f, w * 0.18f, h * 0.50f, w * 0.25f, h * 0.72f)
                    close()
                }
                drawPath(
                    path = cloud,
                    color = Color.White.copy(alpha = 0.95f),
                    style = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                val play = Path().apply {
                    moveTo(w * 0.46f, h * 0.43f)
                    lineTo(w * 0.46f, h * 0.65f)
                    lineTo(w * 0.65f, h * 0.54f)
                    close()
                }
                drawPath(play, color = Color.White)
            }
        } else {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.56f))
        }
    }
}

/** Logo + "سحاب" wordmark + "(Sahab IPTV)" caption matching reference layout while preserving Sahab identity. */
@Composable
fun BrandMark(
    subtitle: String? = "(Sahab IPTV)",
    logoSize: Dp = 42.dp,
    titleSize: Int = 20,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BrandLogo(logoSize)
        Spacer(Modifier.width(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy((-2).dp)) {
            Text(
                text = "سحاب",
                color = Color.White,
                fontSize = titleSize.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    color = Palette.TextMuted,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Ticking "now" epoch millis value, refreshed every 30s while lifecycle is STARTED. */
@Composable
fun rememberNow(periodMs: Long = 30_000L): Long {
    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner, periodMs) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            now = System.currentTimeMillis()
            while (true) {
                delay(periodMs)
                now = System.currentTimeMillis()
            }
        }
    }
    return now
}

/** Glass pill: "09:41 م • extra" (extra defaults to today's date). */
@Composable
fun ClockPill(extra: String? = null, modifier: Modifier = Modifier) {
    val now = rememberNow()
    val ar = Locale.forLanguageTag("ar")
    val time = formatNowMillis(now, "hh:mm a", ar)
    val trailing = extra ?: formatNowMillis(now, "EEEE، d MMMM", ar)
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Palette.Glass)
            .border(1.dp, Palette.GlassBorder, RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(time, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Palette.Text, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(6.dp).clip(CircleShape).background(Palette.Glow))
        Spacer(Modifier.width(10.dp))
        Text(trailing, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Palette.Glow, maxLines = 1)
    }
}

/**
 * The top bar shared by every main screen: brand, section tabs with glowing cyan underline,
 * live weather + clock, notification bell, search, and settings avatar button.
 */
@Composable
fun SahabTopBar(
    current: String?,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String = "(Sahab IPTV)",
    showTabs: Boolean = true,
) {
    val onTab = LocalTabNavigator.current
    val displayMode = LocalDisplayMode.current
    val maxWidth = LocalWindowInfo.current.widthDp
    val customization = LocalThemeCustomization.current
    val adaptiveOledNavigation = LocalThemePreferences.current.selectedThemeId == "oled_cinema"
    val showNavigation = showTabs && customization.isVisible("global_navigation") && !adaptiveOledNavigation
    val navigationPlacement = customization.componentPlacement["global_navigation"] ?: "center"

    Column(modifier.fillMaxWidth().background(Palette.CardSurface.copy(alpha = 0.82f))) {
        when (displayMode) {
            DisplayMode.TABLET_OR_TV -> {
                val roomy = maxWidth >= 960.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onBack != null) {
                        GlassIconButton(Ic.Back, Ar.back, onBack, size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    BrandLogo(size = 36.dp)
                    if (showNavigation) {
                        if (navigationPlacement == "center" || navigationPlacement == "end") {
                            Spacer(Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.width(24.dp))
                        }
                        CinematicNavTabsRow(
                            current = current,
                            onTab = onTab,
                            compact = false,
                            scrollable = false,
                        )
                        if (navigationPlacement == "center") Spacer(Modifier.weight(1f))
                        if (navigationPlacement == "start") Spacer(Modifier.weight(1f))
                    }
                    if (!showNavigation || navigationPlacement == "end") Spacer(Modifier.weight(1f))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (roomy) {
                            CompactTopBarInfo()
                        }
                        TopBarProfileButton(
                            active = current == Routes.SETTINGS,
                            onClick = { if (current != Routes.SETTINGS) onTab(Routes.SETTINGS) },
                            size = 38.dp,
                        )
                    }
                }
            }

            DisplayMode.PHONE_LANDSCAPE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onBack != null) {
                        GlassIconButton(Ic.Back, Ar.back, onBack, size = 36.dp)
                    }
                    BrandLogo(size = 32.dp)
                    if (showNavigation) {
                        CinematicNavTabsRow(
                            current = current,
                            onTab = onTab,
                            compact = true,
                            scrollable = true,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    CompactTopBarInfo()
                    TopBarProfileButton(
                        active = current == Routes.SETTINGS,
                        onClick = { if (current != Routes.SETTINGS) onTab(Routes.SETTINGS) },
                        size = 34.dp,
                    )
                }
            }

            DisplayMode.PHONE_PORTRAIT -> {
                val sectionTitle = when (current) {
                    Routes.LIVE -> "البث المباشر"
                    Routes.MOVIES -> "الأفلام"
                    Routes.SERIES -> "المسلسلات"
                    Routes.FAVORITES -> Ar.favorites
                    Routes.INSTANT_WATCH -> "المشاهدة الفورية"
                    Routes.SETTINGS -> "الإعدادات"
                    else -> null
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                    ) {
                        if (onBack != null) {
                            Box(Modifier.align(Alignment.CenterStart)) {
                                GlassIconButton(
                                    icon = Ic.Back,
                                    description = Ar.back,
                                    onClick = onBack,
                                    size = 36.dp,
                                )
                            }
                        }
                        Box(Modifier.align(Alignment.Center)) {
                            if (sectionTitle == null) {
                                BrandMark(subtitle = null, logoSize = 30.dp, titleSize = 18)
                            } else {
                                Text(
                                    text = sectionTitle,
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Box(Modifier.align(Alignment.CenterEnd)) {
                            TopBarProfileButton(
                                active = current == Routes.SETTINGS,
                                onClick = { if (current != Routes.SETTINGS) onTab(Routes.SETTINGS) },
                                size = 34.dp,
                            )
                        }
                    }
                    if (showNavigation) {
                        CinematicNavTabsRow(
                            current = current,
                            onTab = onTab,
                            compact = true,
                            scrollable = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardBorderIdle))
    }
}

