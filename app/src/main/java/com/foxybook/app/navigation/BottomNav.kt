package com.foxybook.app.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.foxybook.app.R
import com.foxybook.app.ui.theme.FoxyTheme

// Корневой маршрут нижней навигации: на нём держится стек вкладок.
// По умолчанию — «Новинки», но может быть переопределён в настройках.
private fun navigateTab(
    navController: NavHostController,
    route: String,
    rootRoute: String
) {
    if (route == rootRoute) {
        navController.navigate(route) {
            popUpTo(rootRoute) { inclusive = true }
        }
    } else {
        navController.navigate(route) {
            popUpTo(rootRoute)
        }
    }
}

private data class NavTabItem(
    val route: String,
    val icon: ImageVector,
    val labelRes: Int
)

private val NavTabs = listOf(
    NavTabItem(Routes.NEW_BOOKS, Icons.Default.Whatshot, R.string.nav_new_books),
    NavTabItem(Routes.SEARCH, Icons.Default.Search, R.string.nav_search),
    NavTabItem(Routes.LIBRARY, Icons.Default.AutoStories, R.string.nav_library),
    NavTabItem(Routes.SETTINGS, Icons.Default.Settings, R.string.nav_settings)
)

@Composable
fun BottomNav(
    navController: NavHostController,
    rootRoute: String = Routes.NEW_BOOKS
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val foxy = FoxyTheme.colors

    Surface(
        color = foxy.navBarBackground,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(thickness = 0.5.dp, color = foxy.navBarDivider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavTabs.forEach { tab ->
                    val selected = currentRoute == tab.route ||
                        (tab.route == Routes.NEW_BOOKS && currentRoute == Routes.ALL_NEW_BOOKS)
                    val tint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(220),
                        label = "nav_tint"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = tween(220),
                        label = "nav_scale"
                    )
                    val indicatorAlpha by animateFloatAsState(
                        targetValue = if (selected) 1f else 0f,
                        animationSpec = tween(220),
                        label = "nav_ind"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (currentRoute != tab.route) {
                                    navigateTab(navController, tab.route, rootRoute)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            tint = tint,
                            modifier = Modifier.size(22.dp).scale(iconScale)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(tab.labelRes),
                            color = tint,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(2.5.dp)
                                .alpha(indicatorAlpha)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────
//  Navigation Rail (landscape mode) — compact, icon-only
// ─────────────────────────────────────────────────────────────────

@Composable
fun NavigationRailSide(
    navController: NavHostController,
    rootRoute: String = Routes.NEW_BOOKS
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val foxy = FoxyTheme.colors

    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(64.dp)
                .background(foxy.navBarBackground)
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NavTabs.forEachIndexed { idx, tab ->
                val isSelected = currentRoute == tab.route ||
                    (tab.route == Routes.NEW_BOOKS && currentRoute == Routes.ALL_NEW_BOOKS)
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) foxy.accentSoft else Color.Transparent,
                    animationSpec = tween(220),
                    label = "rail_bg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(220),
                    label = "rail_tint"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isSelected) 1.08f else 1f,
                    animationSpec = tween(220),
                    label = "rail_scale"
                )

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(bgColor)
                        .clickable {
                            if (currentRoute != tab.route) {
                                navigateTab(navController, tab.route, rootRoute)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = stringResource(tab.labelRes),
                        modifier = Modifier.size(22.dp).scale(scale),
                        tint = iconTint
                    )
                }

                if (idx < NavTabs.lastIndex) {
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(0.5.dp)
                .background(foxy.navBarDivider)
        )
    }
}
