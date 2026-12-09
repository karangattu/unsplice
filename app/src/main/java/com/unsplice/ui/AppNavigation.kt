package com.unsplice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight

/** Where the app is right now. [depth] orders screens so a deeper one slides in over a shallower one. */
internal sealed interface Screen {
    val depth: Int
    data object Home : Screen { override val depth = 0 }
    data object Discover : Screen { override val depth = 1 }
    data object UpNext : Screen { override val depth = 2 }
    data class Show(val podcastId: String) : Screen { override val depth = 3 }
    data object Settings : Screen { override val depth = 4 }
}

/**
 * Tabs drift in from the direction of travel. A show pushes in from the right over the library,
 * and slides away to the right again when the user goes back.
 */
internal fun screenTransition(initial: Screen, target: Screen): ContentTransform {
    if (initial is Screen.Show || target is Screen.Show) {
        return if (target is Screen.Show) {
            slideInHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle)) { it }
                .togetherWith(
                    slideOutHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Leave)) { -it / 4 } +
                        fadeOut(tween(UnspliceMotion.Slow))
                )
                .apply { targetContentZIndex = 1f }
        } else {
            (slideInHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle)) { -it / 4 } + fadeIn(tween(UnspliceMotion.Quick)))
                .togetherWith(slideOutHorizontally(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Leave)) { it })
                .apply { targetContentZIndex = -1f }
        }
    }
    val direction = if (target.depth >= initial.depth) 1 else -1
    return (slideInHorizontally(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)) { direction * it / 12 } +
        fadeIn(tween(UnspliceMotion.Quick)))
        .togetherWith(
            slideOutHorizontally(tween(UnspliceMotion.Quick, easing = UnspliceMotion.Leave)) { -direction * it / 12 } +
                fadeOut(tween(UnspliceMotion.Quick))
        )
}


@Composable
internal fun NavDestinationIcon(destination: String, icon: ImageVector, upcomingCount: Int) {
    if (destination == "Up Next") {
        BadgedBox(
            badge = {
                AnimatedVisibility(
                    visible = upcomingCount > 0,
                    enter = scaleIn(UnspliceMotion.pop()) + fadeIn(tween(UnspliceMotion.Quick)),
                    exit = scaleOut(tween(UnspliceMotion.Quick)) + fadeOut(tween(UnspliceMotion.Quick))
                ) {
                    Badge(containerColor = UnsplicePrimary, contentColor = UnspliceOnPrimary) {
                        RollingCountText(
                            count = upcomingCount,
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = UnspliceOnPrimary
                        )
                    }
                }
            }
        ) {
            Icon(icon, contentDescription = null)
        }
    } else {
        Icon(icon, contentDescription = null)
    }
}

@Composable
internal fun MainNavigationRail(
    modifier: Modifier = Modifier,
    currentTab: String,
    upcomingCount: Int,
    onSelect: (String) -> Unit
) {
    NavigationRail(modifier = modifier, containerColor = UnspliceSurface) {
        Spacer(Modifier.weight(1f))
        listOf(
            Triple("Home", Icons.Filled.LibraryMusic, "Home"),
            Triple("Discover", Icons.Filled.Search, "Discover"),
            Triple("Up Next", Icons.AutoMirrored.Filled.QueueMusic, "Up Next")
        ).forEach { (label, icon, destination) ->
            val isSelected = currentTab == destination
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(destination) },
                icon = { NavDestinationIcon(destination, icon, upcomingCount) },
                label = { Text(label, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = UnsplicePrimary,
                    selectedTextColor = UnsplicePrimary,
                    indicatorColor = UnsplicePrimary.copy(alpha = 0.14f),
                    unselectedIconColor = UnspliceMuted,
                    unselectedTextColor = UnspliceMuted
                )
            )
        }
        Spacer(Modifier.weight(1f))
    }
}
