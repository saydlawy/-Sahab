package com.saydlawy.sahab.ui.browse.layouts.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.data.Poster
import com.saydlawy.sahab.ui.browse.FocusedPosterDetails
import com.saydlawy.sahab.ui.components.Ic
import com.saydlawy.sahab.ui.components.RemoteImage
import com.saydlawy.sahab.ui.components.qualityOf
import com.saydlawy.sahab.ui.theme.Palette

@Composable
internal fun CinemaHeroBanner(
    poster: Poster,
    details: FocusedPosterDetails?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    isFavorite: Boolean = false,
    canCycle: Boolean = false,
    onPrevHero: () -> Unit = {},
    onNextHero: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val activeDetails = details?.takeIf { it.poster.id == poster.id }
    val year = activeDetails?.year?.ifBlank { poster.year } ?: poster.year
    val rating = activeDetails?.rating?.ifBlank { poster.rating } ?: poster.rating
    val genre = activeDetails?.genre?.ifBlank { poster.genre } ?: poster.genre
    val runtime = activeDetails?.runtime.orEmpty()
    val plot = activeDetails?.plot.orEmpty().trim()
    val quality = qualityOf(poster.name).orEmpty()
    val genrePills = genre.split(",", "،", "/").map { it.trim() }.filter { it.isNotBlank() }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val plotIsArabic = plot.any { it in '\u0600'..'\u06FF' }

    val shape = RoundedCornerShape(20.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF0A0D13))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onOpen),
    ) {
        val isCompact = maxWidth < 430.dp
        val plotMaxLines = if (maxHeight < 215.dp) 2 else 3
        val posterWidth = maxHeight * (2f / 3f)
        val posterRatio = (posterWidth / maxWidth).coerceIn(0.18f, 0.38f)
        val clearStop = (posterRatio * 0.45f).coerceIn(0.08f, 0.22f)
        val blendStop = (posterRatio * 0.92f).coerceIn(0.18f, 0.40f)
        val darkStop = (posterRatio + 0.18f).coerceIn(0.36f, 0.64f)

        // 1. خلفية مموّهة بألوان البوستر لدمج بصري ناعم
        RemoteImage(
            url = poster.image,
            fallbackUrl = poster.fallbackImage,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(28.dp)
                .alpha(0.55f),
        )

        // 2. البوستر الأصلي على اليسار (End في RTL) واضح تماماً بدون تكبير مشوّه
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .aspectRatio(2f / 3f),
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(
                url = poster.image,
                fallbackUrl = poster.fallbackImage,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 3. تدرج دمج مضبوط لـ RTL: شفاف فوق البوستر (يسار) وداكن تحت المعلومات (يمين)
        val blendBrush = if (isRtl) {
            Brush.horizontalGradient(
                0.0f to Color.Transparent,
                clearStop to Color.Transparent,
                blendStop to Color(0xFF07090F).copy(alpha = 0.72f),
                darkStop to Color(0xFF07090F).copy(alpha = 0.93f),
                1.0f to Color(0xFF06080D).copy(alpha = 0.97f),
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color(0xFF06080D).copy(alpha = 0.97f),
                (1f - darkStop) to Color(0xFF07090F).copy(alpha = 0.93f),
                (1f - blendStop) to Color(0xFF07090F).copy(alpha = 0.72f),
                (1f - clearStop) to Color.Transparent,
                1.0f to Color.Transparent,
            )
        }
        Box(Modifier.fillMaxSize().background(blendBrush))

        // تدرج سفلي خفيف لإبراز الأزرار
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1.0f to Color(0xFF05070B).copy(alpha = 0.55f),
                    ),
                ),
        )

        // 4. معلومات العمل والأزرار على اليمين (Start في RTL)
        val infoFraction = (1f - posterRatio + 0.02f).coerceIn(0.62f, 0.80f)
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(infoFraction)
                .fillMaxHeight()
                .padding(
                    horizontal = if (isCompact) 14.dp else 20.dp,
                    vertical = if (isCompact) 12.dp else 14.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // صف الشارات العلوي (متكامل في البورتريه واللاندسكيب)
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassPill(text = "مميز", accent = true)
                if (rating.isNotBlank()) GlassPill(text = "★ $rating", textColor = Palette.Gold)
                if (year.isNotBlank()) GlassPill(text = year)
                if (runtime.isNotBlank()) GlassPill(text = runtime)
                if (!isCompact && quality.isNotBlank()) GlassPill(text = quality, textColor = Palette.FocusCyan)
                genrePills.take(if (isCompact) 1 else 2).forEach { GlassPill(text = it) }
            }

            // العنوان والوصف باتجاه تلقائي حسب لغة القصة (weight يمنع ضغط الأزرار السفلية)
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = poster.name,
                    color = Color.White,
                    fontSize = if (isCompact) 18.sp else 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (plot.isNotBlank()) {
                    val plotDir = if (plotIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                    CompositionLocalProvider(LocalLayoutDirection provides plotDir) {
                        Text(
                            text = plot,
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = if (isCompact) 11.sp else 12.sp,
                            lineHeight = if (isCompact) 15.sp else 16.5.sp,
                            maxLines = plotMaxLines,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = if (plotIsArabic) TextAlign.Right else TextAlign.Left,
                            modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                        )
                    }
                }
            }

            // أزرار التحكم (مشاهدة + مفضلة + أسهم التنقل)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    var playFocused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (playFocused) Palette.FocusCyan else Color.White)
                            .border(
                                width = if (playFocused) 2.dp else 0.dp,
                                color = if (playFocused) Color.White else Color.Transparent,
                                shape = CircleShape,
                            )
                            .onFocusChanged { playFocused = it.isFocused }
                            .clickable(onClick = onOpen)
                            .padding(
                                horizontal = if (isCompact) 14.dp else 18.dp,
                                vertical = if (isCompact) 7.dp else 8.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Ic.Play,
                            contentDescription = null,
                            tint = Color(0xFF0A0D14),
                            modifier = Modifier.size(if (isCompact) 14.dp else 16.dp),
                        )
                        Text(
                            text = "مشاهدة",
                            color = Color(0xFF0A0D14),
                            fontSize = if (isCompact) 12.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    var favFocused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (favFocused) Palette.FocusCyan.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f))
                            .border(
                                width = if (favFocused) 2.dp else 1.dp,
                                color = if (favFocused) Palette.FocusCyan else Color.White.copy(alpha = 0.24f),
                                shape = CircleShape,
                            )
                            .onFocusChanged { favFocused = it.isFocused }
                            .clickable(onClick = onToggleFavorite)
                            .padding(
                                horizontal = if (isCompact) 11.dp else 14.dp,
                                vertical = if (isCompact) 7.dp else 8.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Ic.HeartOutline,
                            contentDescription = null,
                            tint = if (isFavorite) Palette.Glow else Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                        if (!isCompact) {
                            Text(
                                text = if (isFavorite) "في المفضلة" else "المفضلة",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                if (canCycle) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeroArrowButton(symbol = "‹", onClick = onPrevHero)
                        HeroArrowButton(symbol = "›", onClick = onNextHero)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroArrowButton(symbol: String, onClick: () -> Unit) {
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (focused) Palette.FocusCyan.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.42f))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Palette.FocusCyan else Color.White.copy(alpha = 0.22f),
                shape = CircleShape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun GlassPill(
    text: String,
    accent: Boolean = false,
    textColor: Color = Color.White.copy(alpha = 0.92f),
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (accent) Color.White.copy(alpha = 0.22f)
                else Color.Black.copy(alpha = 0.40f),
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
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
