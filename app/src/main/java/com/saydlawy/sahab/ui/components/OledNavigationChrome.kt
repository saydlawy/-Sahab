package com.saydlawy.sahab.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saydlawy.sahab.ui.DisplayMode
import com.saydlawy.sahab.ui.Routes
import com.saydlawy.sahab.ui.theme.Palette
import com.saydlawy.sahab.util.Ar

private data class ChromeTab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val chromeTabs = listOf(
    ChromeTab(Routes.HOME, Ar.home, Ic.Home),
    ChromeTab(Routes.LIVE, "البث", Ic.Tv),
    ChromeTab(Routes.MOVIES, "الأفلام", Ic.Movie),
    ChromeTab(Routes.SERIES, "المسلسلات", Ic.Series),
    ChromeTab(Routes.FAVORITES, Ar.favorites, Ic.Heart),
    ChromeTab(Routes.INSTANT_WATCH, "فورية", Ic.Play),
)

@Composable
internal fun OledNavigationChrome(current: String?, onTab: (String) -> Unit, mode: DisplayMode) {
    val activeTabFocus = remember(current) { FocusRequester() }
    if (mode == DisplayMode.PHONE_PORTRAIT) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Palette.CardSurface.copy(alpha = 0.96f)),
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardBorderIdle))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(63.dp)
                    .focusGroup()
                    .focusRestorer()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chromeTabs.forEach { tab ->
                    ChromeTabItem(
                        tab = tab,
                        current = current,
                        onTab = onTab,
                        vertical = true,
                        modifier = if (tab.route == current) Modifier.focusRequester(activeTabFocus) else Modifier,
                    )
                }
            }
        }
    } else {
        val isLandscapePhone = mode == DisplayMode.PHONE_LANDSCAPE
        val railWidth = if (isLandscapePhone) 64.dp else 72.dp
        Row(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .background(Palette.CardSurface.copy(alpha = 0.96f)),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusGroup()
                    .focusRestorer()
                    .padding(vertical = if (isLandscapePhone) 10.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isLandscapePhone) 6.dp else 12.dp),
        ) {
            chromeTabs.forEach { tab ->
                ChromeTabItem(
                    tab = tab,
                    current = current,
                    onTab = onTab,
                    vertical = false,
                    modifier = if (tab.route == current) Modifier.focusRequester(activeTabFocus) else Modifier,
                )
            }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.CardBorderIdle))
        }
    }
}

@Composable
private fun ChromeTabItem(
    tab: ChromeTab,
    current: String?,
    onTab: (String) -> Unit,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val selected = current == tab.route
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        focused -> Palette.FocusCyan.copy(alpha = 0.24f)
        selected -> Palette.FocusCyan.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    val iconTint = if (focused || selected) Palette.FocusCyan else Palette.TextMuted
    val textTint = if (focused || selected) Color.White else Palette.TextMuted
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .then(
                when {
                    focused -> Modifier.border(1.5.dp, Palette.FocusCyan, RoundedCornerShape(12.dp))
                    selected -> Modifier.border(1.dp, Palette.FocusCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    else -> Modifier
                },
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onTab(tab.route) }
            .padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        SahabIcon(tab.icon, tab.label, Modifier.size(if (vertical) 20.dp else 22.dp), iconTint)
        if (vertical) {
            Text(
                text = tab.label,
                color = textTint,
                fontSize = 10.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}
