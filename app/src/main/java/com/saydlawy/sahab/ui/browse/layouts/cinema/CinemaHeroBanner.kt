package com.saydlawy.sahab.ui.browse.layouts.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    modifier: Modifier = Modifier,
) {
    val activeDetails = details?.takeIf { it.poster.id == poster.id }
    val year = activeDetails?.year?.ifBlank { poster.year } ?: poster.year
    val rating = activeDetails?.rating?.ifBlank { poster.rating } ?: poster.rating
    val genre = activeDetails?.genre?.ifBlank { poster.genre } ?: poster.genre
    val runtime = activeDetails?.runtime.orEmpty()
    val plot = activeDetails?.plot.orEmpty()
    val quality = qualityOf(poster.name).orEmpty()
    val genrePills = genre.split(",", "،", "/").map { it.trim() }.filter { it.isNotBlank() }.take(2)

    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF0B0E14))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onOpen),
    ) {
        // 1. خلفية سينمائية غنية بألوان البوستر نفسه (إضاءة واضحة غير باهتة)
        RemoteImage(
            url = poster.image,
            fallbackUrl = poster.fallbackImage,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(32.dp)
                .alpha(0.62f),
        )

        // 2. البوستر الأصلي في اليسار (End في RTL) بحجمه الطبيعي مدمجاً بدون إطار جامد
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

        // 3. تدرج دمج سينمائي: داكن تحت النصوص (اليمين) وشفاف تدريجياً فوق البوستر (اليسار)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xFF07090E).copy(alpha = 0.94f),
                        0.45f to Color(0xFF090C13).copy(alpha = 0.80f),
                        0.72f to Color(0xFF090C13).copy(alpha = 0.28f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        // تدرج سفلي خفيف لإبراز الأزرار
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.65f to Color.Transparent,
                        1.0f to Color(0xFF06080C).copy(alpha = 0.72f),
                    ),
                ),
        )

        // 4. معلومات العمل والأزرار في اليمين (Start في RTL)
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.74f)
                .fillMaxHeight()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // صف الشارات العلوي الزجاجي
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassPill(text = "مميز", accent = true)
                genrePills.forEach { g -> GlassPill(text = g) }
                if (rating.isNotBlank()) GlassPill(text = "★ $rating", textColor = Palette.Gold)
                if (year.isNotBlank()) GlassPill(text = year)
                if (quality.isNotBlank()) GlassPill(text = quality, textColor = Palette.FocusCyan)
                if (runtime.isNotBlank()) GlassPill(text = runtime)
            }

            // العنوان والوصف
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = poster.name,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (plot.isNotBlank()) {
                    Text(
                        text = plot,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // أزرار التحكم (مشاهدة أبيض بارز + مفضلة زجاجي مثل المرجع)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onOpen)
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Ic.Play,
                        contentDescription = null,
                        tint = Color(0xFF0A0D14),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "مشاهدة",
                        color = Color(0xFF0A0D14),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable(onClick = onToggleFavorite)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Ic.HeartOutline,
                        contentDescription = null,
                        tint = if (isFavorite) Palette.Glow else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (isFavorite) "في المفضلة" else "المفضلة",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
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
                else Color.Black.copy(alpha = 0.36f),
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
