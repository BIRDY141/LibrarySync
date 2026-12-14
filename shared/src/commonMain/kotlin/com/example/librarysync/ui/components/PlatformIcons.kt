package com.example.librarysync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.librarysync.domain.model.GamePlatform

@Composable
fun PlatformIcon(
    platform: GamePlatform,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Icon(
        imageVector = platform.vectorIcon(),
        contentDescription = platform.displayName,
        tint = tint,
        modifier = modifier,
    )
}

@Composable
fun PlatformBadge(
    platform: GamePlatform,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 9.dp,
                vertical = if (compact) 3.dp else 4.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            PlatformIcon(
                platform = platform,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(if (compact) 12.dp else 13.dp),
            )
            if (!compact) {
                Text(
                    text = platform.shortName,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

fun GamePlatform.vectorIcon(): ImageVector = when (this) {
    GamePlatform.STEAM -> SteamVectorIcon
    GamePlatform.GOG -> GogVectorIcon
    GamePlatform.EPIC -> EpicVectorIcon
    GamePlatform.EA -> EaVectorIcon
    GamePlatform.UBISOFT -> UbisoftVectorIcon
}

private val SteamVectorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SteamIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 13.09f, 2.18f, 14.13f, 2.5f, 15.11f)
            lineTo(7.45f, 17.16f)
            curveTo(8.18f, 16.69f, 9.1f, 16.64f, 9.89f, 17.07f)
            lineTo(12.23f, 13.68f)
            curveTo(12.21f, 13.45f, 12.2f, 13.23f, 12.2f, 13f)
            curveTo(12.2f, 10.68f, 14.08f, 8.8f, 16.4f, 8.8f)
            curveTo(18.72f, 8.8f, 20.6f, 10.68f, 20.6f, 13f)
            curveTo(20.6f, 15.32f, 18.72f, 17.2f, 16.4f, 17.2f)
            lineTo(12.92f, 19.69f)
            curveTo(12.74f, 20.67f, 12.01f, 21.48f, 11.01f, 21.8f)
            curveTo(11.33f, 21.93f, 11.66f, 22f, 12f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
            close()
            moveTo(16.4f, 10.6f)
            curveTo(15.07f, 10.6f, 14f, 11.67f, 14f, 13f)
            curveTo(14f, 14.33f, 15.07f, 15.4f, 16.4f, 15.4f)
            curveTo(17.73f, 15.4f, 18.8f, 14.33f, 18.8f, 13f)
            curveTo(18.8f, 11.67f, 17.73f, 10.6f, 16.4f, 10.6f)
            close()
        }
    }.build()
}

private val GogVectorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GogIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            lineTo(20.5f, 7f)
            lineTo(20.5f, 17f)
            lineTo(12f, 22f)
            lineTo(3.5f, 17f)
            lineTo(3.5f, 7f)
            close()
            moveTo(12f, 6.5f)
            lineTo(7.5f, 9.2f)
            lineTo(7.5f, 14.8f)
            lineTo(12f, 17.5f)
            lineTo(16.5f, 14.8f)
            lineTo(16.5f, 11.5f)
            lineTo(12f, 11.5f)
            lineTo(12f, 13.7f)
            lineTo(14.2f, 13.7f)
            lineTo(12f, 15f)
            lineTo(9.8f, 13.6f)
            lineTo(9.8f, 10.4f)
            lineTo(12f, 9f)
            lineTo(14.6f, 10.5f)
            lineTo(16.3f, 8.9f)
            close()
        }
    }.build()
}

private val EpicVectorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "EpicIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 3f)
            lineTo(20f, 3f)
            lineTo(20f, 16.2f)
            lineTo(12f, 21.5f)
            lineTo(4f, 16.2f)
            close()
            moveTo(8.2f, 7f)
            lineTo(8.2f, 15f)
            lineTo(15.8f, 15f)
            lineTo(15.8f, 13f)
            lineTo(10.6f, 13f)
            lineTo(10.6f, 11.8f)
            lineTo(14.6f, 11.8f)
            lineTo(14.6f, 10f)
            lineTo(10.6f, 10f)
            lineTo(10.6f, 8.9f)
            lineTo(15.6f, 8.9f)
            lineTo(15.6f, 7f)
            close()
        }
    }.build()
}

private val EaVectorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "EaIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
            close()
            moveTo(6.2f, 9f)
            lineTo(11.6f, 9f)
            lineTo(10.7f, 10.8f)
            lineTo(7.4f, 10.8f)
            lineTo(6.9f, 11.8f)
            lineTo(10.1f, 11.8f)
            lineTo(9.3f, 13.4f)
            lineTo(6.1f, 13.4f)
            lineTo(5.6f, 14.4f)
            lineTo(10.4f, 14.4f)
            lineTo(13.8f, 8f)
            lineTo(15.6f, 8f)
            lineTo(18.6f, 15f)
            lineTo(16.4f, 15f)
            lineTo(15.8f, 13.5f)
            lineTo(13.2f, 13.5f)
            lineTo(12.2f, 15.6f)
            lineTo(4.2f, 15.6f)
            close()
        }
    }.build()
}

private val UbisoftVectorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "UbisoftIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2.5f)
            curveTo(6.75f, 2.5f, 2.5f, 6.75f, 2.5f, 12f)
            curveTo(2.5f, 17.25f, 6.75f, 21.5f, 12f, 21.5f)
            curveTo(17.25f, 21.5f, 21.5f, 17.25f, 21.5f, 12f)
            curveTo(21.5f, 8.2f, 19.2f, 4.9f, 15.8f, 3.4f)
            lineTo(14.5f, 5.9f)
            curveTo(16.9f, 6.9f, 18.6f, 9.2f, 18.6f, 12f)
            curveTo(18.6f, 15.6f, 15.6f, 18.6f, 12f, 18.6f)
            curveTo(8.4f, 18.6f, 5.4f, 15.6f, 5.4f, 12f)
            curveTo(5.4f, 9.1f, 7.6f, 6.8f, 10.5f, 6.4f)
            curveTo(13.1f, 6.1f, 15.4f, 8.1f, 15.4f, 10.8f)
            curveTo(15.4f, 12.9f, 13.7f, 14.6f, 11.6f, 14.6f)
            curveTo(9.9f, 14.6f, 8.6f, 13.3f, 8.6f, 11.6f)
            curveTo(8.6f, 10.3f, 9.6f, 9.2f, 10.9f, 9.2f)
            curveTo(11.9f, 9.2f, 12.6f, 9.9f, 12.6f, 10.8f)
            curveTo(12.6f, 11.5f, 12.1f, 12f, 11.4f, 12f)
            curveTo(11.1f, 12f, 10.8f, 11.8f, 10.8f, 11.5f)
            curveTo(10.8f, 11.2f, 11f, 11f, 11.3f, 11f)
            lineTo(11.3f, 9.9f)
            curveTo(10.4f, 9.9f, 9.6f, 10.7f, 9.6f, 11.6f)
            curveTo(9.6f, 12.8f, 10.5f, 13.6f, 11.6f, 13.6f)
            curveTo(13.1f, 13.6f, 14.3f, 12.3f, 14.3f, 10.8f)
            curveTo(14.3f, 8.5f, 12.4f, 6.8f, 10.1f, 7.2f)
            curveTo(7.4f, 7.6f, 5.4f, 10f, 5.8f, 12.8f)
            curveTo(6.2f, 15.9f, 8.9f, 18.2f, 12f, 18.2f)
            curveTo(15.5f, 18.2f, 18.4f, 15.3f, 18.4f, 11.8f)
            curveTo(18.4f, 7.4f, 14.9f, 4.1f, 12f, 2.5f)
            close()
        }
    }.build()
}
