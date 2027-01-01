package io.github.mikan256.flaxiapulse.ui.arcade

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.mikan256.flaxiapulse.R

/**
 * Utility actions for the inline Arcade player: reload, version history and the fullscreen
 * toggle. Rendered as a compact vertical group at the top of the right-side action rail so it
 * never covers the game's own top header controls. The immersive-bar / back handling lives here
 * too and stays active while fullscreen.
 */
@Composable
internal fun ArcadeUtilityRailGroup(
    state: GamePlayerState,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ArcadeImmersiveBars(active = isFullscreen)
    BackHandler(enabled = isFullscreen) { onToggleFullscreen() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!isFullscreen && state.post != null) {
            val reloadLabel = stringResource(R.string.arcade_refresh)
            ArcadeGlassIconButton(
                label = reloadLabel,
                onClick = state::requestReload,
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = reloadLabel,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (state.post != null && !state.isSwf && state.versions.isNotEmpty()) {
            val versionsLabel = stringResource(R.string.arcade_versions)
            ArcadeGlassIconButton(
                label = versionsLabel,
                onClick = state::openVersions,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.List,
                    contentDescription = versionsLabel,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        val fullscreenLabel = stringResource(
            if (isFullscreen) R.string.arcade_exit_fullscreen else R.string.arcade_fullscreen,
        )
        ArcadeGlassIconButton(
            label = fullscreenLabel,
            onClick = onToggleFullscreen,
        ) {
            Icon(
                imageVector = if (isFullscreen) {
                    ArcadeFullscreenExitIcon
                } else {
                    ArcadeFullscreenEnterIcon
                },
                contentDescription = fullscreenLabel,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ArcadeGlassIconButton(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Hides the system bars while the inline game is fullscreen and restores the previous
 * visibility when exiting or leaving the screen. Uses the framework immersive flags (stable
 * on minSdk 26) to avoid an extra dependency.
 */
@Composable
private fun ArcadeImmersiveBars(active: Boolean) {
    val context = LocalContext.current
    DisposableEffect(active) {
        val window = context.findActivity()?.window
        if (active && window != null) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                )
        }
        onDispose {
            if (window != null) {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// Material-style "fullscreen / enter" corner glyph, defined locally because the app only
// depends on material-icons-core (which does not include Fullscreen).
private val ArcadeFullscreenEnterIcon: ImageVector = ImageVector.Builder(
    name = "ArcadeFullscreenEnter",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.White)) {
        moveTo(7f, 14f)
        lineTo(5f, 14f)
        lineTo(5f, 19f)
        lineTo(10f, 19f)
        lineTo(10f, 17f)
        lineTo(7f, 17f)
        close()
        moveTo(5f, 10f)
        lineTo(7f, 10f)
        lineTo(7f, 7f)
        lineTo(10f, 7f)
        lineTo(10f, 5f)
        lineTo(5f, 5f)
        close()
        moveTo(17f, 17f)
        lineTo(14f, 17f)
        lineTo(14f, 19f)
        lineTo(19f, 19f)
        lineTo(19f, 14f)
        lineTo(17f, 14f)
        close()
        moveTo(14f, 5f)
        lineTo(14f, 7f)
        lineTo(17f, 7f)
        lineTo(17f, 10f)
        lineTo(19f, 10f)
        lineTo(19f, 5f)
        close()
    }
}.build()

// Material-style "fullscreen / exit" corner glyph.
private val ArcadeFullscreenExitIcon: ImageVector = ImageVector.Builder(
    name = "ArcadeFullscreenExit",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.White)) {
        moveTo(5f, 16f)
        lineTo(8f, 16f)
        lineTo(8f, 19f)
        lineTo(10f, 19f)
        lineTo(10f, 14f)
        lineTo(5f, 14f)
        close()
        moveTo(8f, 8f)
        lineTo(5f, 8f)
        lineTo(5f, 10f)
        lineTo(10f, 10f)
        lineTo(10f, 5f)
        lineTo(8f, 5f)
        close()
        moveTo(14f, 19f)
        lineTo(16f, 19f)
        lineTo(16f, 16f)
        lineTo(19f, 16f)
        lineTo(19f, 14f)
        lineTo(14f, 14f)
        close()
        moveTo(16f, 8f)
        lineTo(16f, 5f)
        lineTo(14f, 5f)
        lineTo(14f, 10f)
        lineTo(19f, 10f)
        lineTo(19f, 8f)
        close()
    }
}.build()
