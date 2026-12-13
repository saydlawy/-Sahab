package com.saydlawy.sahab.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.saydlawy.sahab.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.data.Poster
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.components.DotTitle
import com.saydlawy.sahab.ui.components.ProgressLine
import com.saydlawy.sahab.ui.components.RemoteImage
import com.saydlawy.sahab.ui.theme.Palette

internal enum class DetailDeviceClass {
    PHONE_PORTRAIT,
    PHONE_LANDSCAPE,
    TABLET,
    TV,
}

internal data class DetailLayoutSpec(
    val deviceClass: DetailDeviceClass,
    val horizontalPadding: Dp,
    val heroPosterWidth: Dp,
    val titleFontSize: TextUnit,
    val titleLineHeight: TextUnit,
    val useTwoColumns: Boolean,
    val compactActions: Boolean,
    val suggestedCardWidth: Dp,
)

internal fun resolveDetailLayoutSpec(displayMode: DisplayMode, maxWidth: Dp): DetailLayoutSpec {
    return when {
        displayMode == DisplayMode.PHONE_PORTRAIT -> DetailLayoutSpec(
            deviceClass = DetailDeviceClass.PHONE_PORTRAIT,
            horizontalPadding = 12.dp,
            heroPosterWidth = 104.dp,
            titleFontSize = 24.sp,
            titleLineHeight = 28.sp,
            useTwoColumns = false,
            compactActions = true,
            suggestedCardWidth = 104.dp,
        )
        displayMode == DisplayMode.PHONE_LANDSCAPE -> DetailLayoutSpec(
            deviceClass = DetailDeviceClass.PHONE_LANDSCAPE,
            horizontalPadding = 16.dp,
            heroPosterWidth = 112.dp,
            titleFontSize = 26.sp,
            titleLineHeight = 30.sp,
            useTwoColumns = true,
            compactActions = false,
            suggestedCardWidth = 112.dp,
        )
        maxWidth >= 960.dp -> DetailLayoutSpec(
            deviceClass = DetailDeviceClass.TV,
            horizontalPadding = 28.dp,
            heroPosterWidth = 164.dp,
            titleFontSize = 44.sp,
            titleLineHeight = 50.sp,
            useTwoColumns = true,
            compactActions = false,
            suggestedCardWidth = 136.dp,
        )
        else -> DetailLayoutSpec(
            deviceClass = DetailDeviceClass.TABLET,
            horizontalPadding = 22.dp,
            heroPosterWidth = 142.dp,
            titleFontSize = 36.sp,
            titleLineHeight = 42.sp,
            useTwoColumns = true,
            compactActions = false,
            suggestedCardWidth = 124.dp,
        )
    }
}

internal fun isTmdbImageUrl(url: String): Boolean {
    if (url.isBlank()) return false
    return url.contains("tmdb.org", ignoreCase = true) ||
        url.contains("themoviedb.org", ignoreCase = true)
}

internal fun isMostlyArabicText(text: String): Boolean {
    var arabic = 0
    var latin = 0
    for (ch in text) {
        when (ch) {
            in '\u0600'..'\u06FF', in '\u0750'..'\u077F', in '\u08A0'..'\u08FF' -> arabic++
            in 'A'..'Z', in 'a'..'z' -> latin++
        }
    }
    return arabic >= latin
}

@Composable
internal fun DetailFullScreenBackdrop(
    backdropUrl: String,
    scrollAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val tmdbUrl = remember(backdropUrl) { if (isTmdbImageUrl(backdropUrl)) backdropUrl else "" }
    Box(modifier = modifier.fillMaxSize().background(Palette.CinematicBg)) {
        if (tmdbUrl.isNotBlank() && scrollAlpha > 0.02f) {
            RemoteImage(
                url = tmdbUrl,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(scrollAlpha.coerceIn(0.35f, 1.0f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Palette.CinematicBg.copy(alpha = 0.06f),
                            0.50f to Palette.CinematicBg.copy(alpha = 0.22f),
                            0.82f to Palette.CinematicBg.copy(alpha = 0.68f),
                            1.0f to Palette.CinematicBg.copy(alpha = 0.94f),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.55f to Palette.CinematicBg.copy(alpha = 0.22f),
                            1.0f to Palette.CinematicBg.copy(alpha = 0.52f),
                        ),
                    ),
            )
        }
    }
}

private val CinematicTitleFontFamily = FontFamily(
    Font(R.font.cairo_black, FontWeight.Black),
)

@Composable
internal fun LuxuryCinematicTitle(
    title: String,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    maxLines: Int = 2,
    depth: Int = 3,
    modifier: Modifier = Modifier,
) {
    val isArabic = remember(title) { isMostlyArabicText(title) }
    val metallicBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFF6E6C2),
                Color(0xFFD2DCEB),
            ),
        )
    }
    val baseStyle = TextStyle(
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Black,
        fontFamily = CinematicTitleFontFamily,
        letterSpacing = if (isArabic) 0.sp else 1.2.sp,
    )

    Box(modifier = modifier.fillMaxWidth()) {
        // 1. طبقات التجسيم الثلاثي الأبعاد الخفيف
        for (i in depth downTo 1) {
            val offsetDp = (i * 0.9f).dp
            val extrusionColor = if (i > depth / 2) Color(0xFF0A0D14) else Color(0xFF232B3B)
            Text(
                text = title,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Right,
                style = baseStyle.copy(color = extrusionColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(x = offsetDp, y = offsetDp),
            )
        }

        // 2. طبقة الحدود الخارجية الحادة
        Text(
            text = title,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Right,
            style = baseStyle.copy(
                color = Color(0xFF090C12),
                drawStyle = Stroke(
                    width = 5f,
                    join = StrokeJoin.Round,
                ),
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        // 3. الطبقة الأمامية بالتدرج المعدني والظل السينمائي
        Text(
            text = title,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Right,
            style = baseStyle.copy(
                brush = metallicBrush,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(0f, 4f),
                    blurRadius = 12f,
                ),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun DetailGlassBadgesRow(
    quality: String?,
    rating: String,
    year: String,
    duration: String,
    genre: String,
    maxGenres: Int,
) {
    val genrePills = remember(genre) {
        genre.split(",", "،", "/").map { it.trim() }.filter { it.isNotBlank() }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!quality.isNullOrBlank()) {
            DetailLuxuryPill(
                text = quality,
                textColor = if (quality == "4K") Palette.Gold else Palette.FocusCyan,
            )
        }
        if (rating.isNotBlank()) DetailLuxuryPill(text = "★ $rating", textColor = Palette.Gold)
        if (year.isNotBlank()) DetailLuxuryPill(text = year)
        if (duration.isNotBlank()) DetailLuxuryPill(text = duration)
        genrePills.take(maxGenres).forEach { DetailLuxuryPill(text = it) }
    }
}

@Composable
internal fun DetailLuxuryPill(
    text: String,
    textColor: Color = Color.White.copy(alpha = 0.94f),
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun DetailHeroExpanded(
    title: String,
    posterUrl: String,
    rating: String,
    year: String,
    duration: String,
    genre: String,
    quality: String?,
    spec: DetailLayoutSpec,
    resumeFraction: Float? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    val posterShape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (spec.deviceClass == DetailDeviceClass.PHONE_PORTRAIT) 6.dp else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(if (spec.deviceClass == DetailDeviceClass.PHONE_PORTRAIT) 12.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // يميناً (Start في RTL): الشارات فوق الاسم + الاسم الفاخر + شريط التقدم + الأزرار
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DetailGlassBadgesRow(
                quality = quality,
                rating = rating,
                year = year,
                duration = duration,
                genre = genre,
                maxGenres = if (spec.deviceClass == DetailDeviceClass.PHONE_PORTRAIT) 1 else 2,
            )

            LuxuryCinematicTitle(
                title = title,
                fontSize = spec.titleFontSize,
                lineHeight = spec.titleLineHeight,
                maxLines = 2,
            )

            if (resumeFraction != null && resumeFraction > 0.01f) {
                ProgressLine(
                    fraction = resumeFraction.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(0.75f),
                    height = 4.dp,
                )
            }

            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (spec.compactActions) 6.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }

        // يساراً (End في RTL): بوستر العمل من سيرفر الاشتراك (يتغير عند اختيار بوستر آخر)
        Box(
            modifier = Modifier
                .width(spec.heroPosterWidth)
                .aspectRatio(2f / 3f)
                .clip(posterShape)
                .background(Color(0xFF0E131C))
                .border(1.5.dp, Color.White.copy(alpha = 0.22f), posterShape),
        ) {
            RemoteImage(
                url = posterUrl,
                fallbackText = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun DetailStickyCompactBar(
    title: String,
    rating: String,
    year: String,
    quality: String?,
    spec: DetailLayoutSpec,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.CinematicBg.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            LuxuryCinematicTitle(
                title = title,
                fontSize = if (spec.deviceClass == DetailDeviceClass.PHONE_PORTRAIT) 15.sp else 18.sp,
                lineHeight = if (spec.deviceClass == DetailDeviceClass.PHONE_PORTRAIT) 18.sp else 22.sp,
                maxLines = 1,
            )
            DetailGlassBadgesRow(
                quality = quality,
                rating = rating,
                year = year,
                duration = "",
                genre = "",
                maxGenres = 0,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
internal fun DetailSuggestedRow(
    title: String,
    items: List<Poster>,
    cardWidth: Dp,
    onSelect: (Poster) -> Unit,
) {
    if (items.isEmpty()) return
    val density = LocalDensity.current
    val wPx = remember(density, cardWidth) { with(density) { cardWidth.roundToPx() } }
    val hPx = remember(wPx) { (wPx * 3) / 2 }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DotTitle(title, Palette.Gold, fontSize = 16.sp)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        ) {
            itemsIndexed(items, key = { idx, item -> "sug_${item.id}_$idx" }) { _, poster ->
                val shape = RoundedCornerShape(12.dp)
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .clickable(interactionSource = interaction, indication = null) { onSelect(poster) },
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(shape)
                            .background(Color(0xFF0E131C))
                            .border(
                                width = if (focused) 2.5.dp else 1.dp,
                                color = if (focused) Palette.FocusCyan else Palette.GlassBorder,
                                shape = shape,
                            ),
                    ) {
                        RemoteImage(
                            url = poster.image,
                            fallbackText = poster.name,
                            contentScale = ContentScale.Crop,
                            targetWidthPx = wPx,
                            targetHeightPx = hPx,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text(
                        text = poster.name,
                        color = if (focused) Color.White else Palette.Text,
                        fontSize = 12.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DetailGlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(Palette.CinematicBg.copy(alpha = 0.48f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}
