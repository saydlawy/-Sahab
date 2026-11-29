package com.saydlawy.sahab.ui.browse.layouts.netflix

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.data.Poster
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.LocalWindowInfo
import com.saydlawy.sahab.ui.LocalDisplayMode
import com.saydlawy.sahab.ui.ScreenFormFactor
import com.saydlawy.sahab.ui.LocalIsTv
import com.saydlawy.sahab.ui.browse.FocusedPosterDetails
import com.saydlawy.sahab.ui.browse.layouts.prime.formatHeroRuntime
import com.saydlawy.sahab.ui.components.Ic
import com.saydlawy.sahab.ui.components.RemoteImage
import com.saydlawy.sahab.ui.components.SahabIcon
import com.saydlawy.sahab.ui.components.TrailerAutoPlayBox
import com.saydlawy.sahab.ui.focus.restorableFocus
import com.saydlawy.sahab.ui.theme.Palette
import com.saydlawy.sahab.util.Ar
import com.saydlawy.sahab.util.RatingSanitizer


/** Full-bleed Netflix TV Hero backdrop fading toward the START/bottom title block and during scroll. */
@Composable
internal fun NetflixBackdrop(
    details: FocusedPosterDetails?,
    scrollAlpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val bg = Palette.CinematicBg
    val compact = LocalDisplayMode.current == DisplayMode.PHONE_PORTRAIT
    val clampedAlpha = scrollAlpha.coerceIn(0f, 1f)

    Box(modifier.fillMaxSize()) {
        if (clampedAlpha > 0.02f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(if (compact) 1f else 0.68f)
                    .then(if (compact) Modifier.height(230.dp) else Modifier.fillMaxHeight(0.72f))
                    .graphicsLayer { alpha = clampedAlpha },
            ) {
                if (details != null) {
                    val isTv = LocalIsTv.current
                    val lightMode = com.saydlawy.sahab.ui.LocalLightEffects.current
                    val primaryImage = details.backdropUrl.ifBlank { details.poster.image }
                    val isLikelyPortraitPoster = details.backdropUrl.isBlank() ||
                        details.backdropUrl == details.poster.image
                    if (!isTv && !lightMode && details.trailerUrl.isNotBlank()) {
                        TrailerAutoPlayBox(
                            trailerUrl = details.trailerUrl,
                            posterUrl = primaryImage,
                            title = details.poster.name,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        RemoteImage(
                            url = primaryImage,
                            fallbackText = details.poster.name,
                            contentScale = ContentScale.Crop,
                            alignment = if (isLikelyPortraitPoster) Alignment.TopCenter else Alignment.Center,
                            targetWidthPx = 960,
                            targetHeightPx = 540,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                val sideStops = if (rtl) {
                    arrayOf(0.0f to bg.copy(alpha = 0.18f), 0.12f to Color.Transparent, 0.72f to bg.copy(alpha = 0.52f), 1.0f to bg)
                } else {
                    arrayOf(0.0f to bg, 0.28f to bg.copy(alpha = 0.52f), 0.88f to Color.Transparent, 1.0f to bg.copy(alpha = 0.18f))
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            if (compact) Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.22f)))
                            else Brush.horizontalGradient(colorStops = sideStops),
                        ),
                )
            }
        }
        // تدرج علوي خفيف + تدرج سفلي سينمائي يبرز الصورة ويدمجها مع الصفوف
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = if (compact) {
                            arrayOf(
                                0.0f to bg.copy(alpha = 0.12f),
                                0.62f to Color.Transparent,
                                1.0f to bg.copy(alpha = 0.78f),
                            )
                        } else {
                            arrayOf(
                                0.0f to bg.copy(alpha = 0.48f),
                                0.14f to bg.copy(alpha = 0.10f),
                                0.38f to Color.Transparent,
                                0.68f to bg.copy(alpha = 0.92f),
                                1.0f to bg,
                            )
                        },
                    ),
                ),
        )
    }
}

@Composable
private fun NetflixHeroButton(
    text: String,
    icon: ImageVector,
    primary: Boolean,
    screenKey: String,
    focusKey: String,
    isDefaultEntry: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val isTv = LocalIsTv.current
    val scale by animateFloatAsState(
        targetValue = if (focused && isTv) 1.05f else 1f,
        animationSpec = tween(130),
        label = "nfHeroBtnScale",
    )
    val shape = RoundedCornerShape(8.dp)
    val bgColor = when {
        primary && focused -> Color(0xFFFF1F2C)
        primary -> Palette.Royal
        focused -> Color.White.copy(alpha = 0.28f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val borderColor = when {
        focused -> Color.White
        primary -> Color.Transparent
        else -> Color.White.copy(alpha = 0.28f)
    }

    Row(
        modifier = Modifier
            .height(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .restorableFocus(screenKey, focusKey, isDefaultEntry = isDefaultEntry)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(bgColor)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        SahabIcon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun NetflixHeroInfo(
    screenKey: String,
    details: FocusedPosterDetails?,
    series: Boolean,
    isFavorite: Boolean,
    hasRecents: Boolean = false,
    onOpen: (Poster) -> Unit,
    onToggleFavorite: (Poster) -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = details ?: return
    val formFactor = LocalWindowInfo.current.formFactor
    val compact = formFactor == ScreenFormFactor.PHONE_PORTRAIT
    val titleSize = when (formFactor) {
        ScreenFormFactor.PHONE_PORTRAIT -> 24.sp
        ScreenFormFactor.TABLET -> 30.sp
        ScreenFormFactor.TV -> 34.sp
    }
    val titleLineHeight = when (formFactor) {
        ScreenFormFactor.PHONE_PORTRAIT -> 30.sp
        ScreenFormFactor.TABLET -> 36.sp
        ScreenFormFactor.TV -> 40.sp
    }
    val cleanRating = RatingSanitizer.format(item.rating)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
        Text(
            text = item.poster.name,
            color = Color.White,
            fontSize = titleSize,
            lineHeight = titleLineHeight,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val metaParts = listOf(
            item.year,
            item.genre.substringBefore(",").trim(),
            formatHeroRuntime(item.runtime),
        ).filter { it.isNotBlank() }
        if (cleanRating.isNotBlank() || metaParts.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (cleanRating.isNotBlank()) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Palette.Gold.copy(alpha = 0.16f))
                            .border(1.dp, Palette.Gold.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "★ $cleanRating",
                            color = Palette.Gold,
                            fontSize = if (compact) 11.sp else 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                metaParts.forEach { part ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Palette.CardSurfaceElevated.copy(alpha = 0.80f))
                            .border(1.dp, Palette.CardBorderIdle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = part,
                            color = Palette.Text,
                            fontSize = if (compact) 10.5.sp else 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (item.plot.isNotBlank()) {
            Text(
                text = item.plot,
                color = Color.White.copy(alpha = 0.86f),
                fontSize = if (compact) 11.5.sp else 12.5.sp,
                lineHeight = if (compact) 16.sp else 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NetflixHeroButton(
                text = Ar.details,
                icon = Ic.Play,
                primary = true,
                screenKey = screenKey,
                focusKey = "nf_hero_details_${item.poster.id}",
                isDefaultEntry = !hasRecents,
                onClick = { onOpen(item.poster) },
            )
            NetflixHeroButton(
                text = if (isFavorite) "في قائمتي" else "+ قائمتي",
                icon = if (isFavorite) Ic.Heart else Ic.HeartOutline,
                primary = false,
                screenKey = screenKey,
                focusKey = "nf_hero_fav_${item.poster.id}",
                isDefaultEntry = false,
                onClick = { onToggleFavorite(item.poster) },
            )
        }
    }
}
