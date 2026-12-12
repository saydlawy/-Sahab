package com.saydlawy.sahab.ui.browse.layouts.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.data.Poster
import com.saydlawy.sahab.ui.browse.FocusedPosterDetails
import com.saydlawy.sahab.ui.components.RemoteImage
import com.saydlawy.sahab.ui.components.Tag
import com.saydlawy.sahab.ui.components.qualityOf
import com.saydlawy.sahab.ui.theme.Palette

@Composable
internal fun CinemaHeroBanner(
    poster: Poster,
    details: FocusedPosterDetails?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDetails = details?.takeIf { it.poster.id == poster.id }
    val year = activeDetails?.year?.ifBlank { poster.year } ?: poster.year
    val rating = activeDetails?.rating?.ifBlank { poster.rating } ?: poster.rating
    val genre = activeDetails?.genre?.ifBlank { poster.genre } ?: poster.genre
    val runtime = activeDetails?.runtime.orEmpty()
    val plot = activeDetails?.plot.orEmpty()
    val quality = qualityOf(poster.name)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0D14))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen),
    ) {
        // خلفية مدمجة من نفس البوستر بتمويه ناعم بدون إظهار تشوه الجودة
        RemoteImage(
            url = poster.image,
            fallbackUrl = poster.fallbackImage,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(26.dp)
                .alpha(0.32f),
        )

        // تدرج داكن مائل للأسود تحت معلومات العمل (اليمين في RTL) ويندمج نحو البوستر (اليسار)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xFF06080D).copy(alpha = 0.96f),
                        0.58f to Color(0xFF080B12).copy(alpha = 0.88f),
                        0.82f to Color(0xFF0B0F18).copy(alpha = 0.45f),
                        1.0f to Color(0xFF080B12).copy(alpha = 0.65f),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // الجزء اليمين (Start في RTL): معلومات الفيلم أو المسلسل
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = poster.name,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (rating.isNotBlank()) Tag("★ $rating", Palette.Gold)
                    if (year.isNotBlank()) Tag(year, Color.White.copy(alpha = 0.85f))
                    if (quality.isNotBlank()) Tag(quality, Palette.FocusCyan)
                    if (runtime.isNotBlank()) Tag(runtime, Palette.TextDim)
                }

                if (genre.isNotBlank()) {
                    Text(
                        text = genre,
                        color = Palette.FocusCyan.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                if (plot.isNotBlank()) {
                    Text(
                        text = plot,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            // الجزء اليسار (End في RTL): بوستر العمل الأصلي بدون تكبير مشوّه
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                RemoteImage(
                    url = poster.image,
                    fallbackUrl = poster.fallbackImage,
                    contentDescription = poster.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
