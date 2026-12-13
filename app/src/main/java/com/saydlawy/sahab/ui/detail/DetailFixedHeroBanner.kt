package com.saydlawy.sahab.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.ui.components.ProgressLine
import com.saydlawy.sahab.ui.components.RemoteImage
import com.saydlawy.sahab.ui.theme.Palette

@Composable
internal fun DetailFixedHeroBanner(
    title: String,
    posterUrl: String,
    backdropUrl: String,
    rating: String,
    year: String,
    duration: String,
    genre: String,
    quality: String?,
    resumeFraction: Float? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val genrePills = genre.split(",", "،", "/").map { it.trim() }.filter { it.isNotBlank() }
    val shape = RoundedCornerShape(20.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF0A0D13))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
    ) {
        val isCompact = maxWidth < 430.dp
        val posterWidth = maxHeight * (2f / 3f)
        val posterRatio = (posterWidth / maxWidth).coerceIn(0.18f, 0.36f)
        val clearStop = (posterRatio * 0.45f).coerceIn(0.08f, 0.22f)
        val blendStop = (posterRatio * 0.92f).coerceIn(0.18f, 0.40f)
        val darkStop = (posterRatio + 0.18f).coerceIn(0.36f, 0.64f)

        // 1. خلفية مموّهة بألوان العمل
        RemoteImage(
            url = backdropUrl.ifBlank { posterUrl },
            fallbackUrl = posterUrl,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(26.dp)
                .alpha(0.48f),
        )

        // 2. البوستر الأصلي على اليسار (End في RTL) واضح تماماً بنسبة 2:3
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .aspectRatio(2f / 3f),
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(
                url = posterUrl,
                fallbackUrl = backdropUrl,
                fallbackText = title,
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

        // 4. المعلومات والأزرار على اليمين (Start في RTL) بدون نص القصة
        val infoFraction = (1f - posterRatio + 0.02f).coerceIn(0.64f, 0.80f)
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(infoFraction)
                .fillMaxHeight()
                .padding(
                    horizontal = if (isCompact) 12.dp else 18.dp,
                    vertical = if (isCompact) 10.dp else 14.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // صف الشارات الزجاجية (بدون M3U8)
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!quality.isNullOrBlank()) {
                    DetailGlassPill(
                        text = quality,
                        textColor = if (quality == "4K") Palette.Gold else Palette.FocusCyan,
                    )
                }
                if (rating.isNotBlank()) DetailGlassPill(text = "★ $rating", textColor = Palette.Gold)
                if (year.isNotBlank()) DetailGlassPill(text = year)
                if (duration.isNotBlank()) DetailGlassPill(text = duration)
                genrePills.take(if (isCompact) 1 else 2).forEach { DetailGlassPill(text = it) }
            }

            // العنوان + شريط التقدم (إن وُجد)
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = if (isCompact) 18.sp else 23.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (resumeFraction != null && resumeFraction > 0.01f) {
                    ProgressLine(
                        fraction = resumeFraction.coerceIn(0f, 1f),
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .padding(top = 6.dp),
                        height = 4.dp,
                    )
                }
            }

            // صف أزرار التحكم
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

@Composable
private fun DetailGlassPill(
    text: String,
    textColor: Color = Color.White.copy(alpha = 0.92f),
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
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
