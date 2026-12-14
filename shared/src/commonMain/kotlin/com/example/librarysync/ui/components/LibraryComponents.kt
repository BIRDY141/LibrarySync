package com.example.librarysync.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.compose.AsyncImagePainter
import com.example.librarysync.domain.model.Game
import com.example.librarysync.domain.model.GamePlatform
import com.example.librarysync.domain.model.PlatformConnection

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlatformFilterBar(
    connections: List<PlatformConnection>,
    selectedPlatforms: Set<GamePlatform>,
    onSelectAll: () -> Unit,
    onTogglePlatform: (GamePlatform) -> Unit,
    modifier: Modifier = Modifier,
) {
    val connectedPlatforms = remember(connections) {
        connections.filter { it.isConnected }.map { it.platform }
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all-platforms") {
            val isAllSelected = selectedPlatforms.isEmpty()
            ToggleButton(
                checked = isAllSelected,
                onCheckedChange = { onSelectAll() },
                shapes = ToggleButtonDefaults.shapes(),
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "All",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }

        items(connectedPlatforms, key = { it.id }) { platform ->
            val checked = platform in selectedPlatforms
            ToggleButton(
                checked = checked,
                onCheckedChange = { onTogglePlatform(platform) },
                shapes = ToggleButtonDefaults.shapes(),
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                PlatformIcon(
                    platform = platform,
                    tint = if (checked) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = platform.shortName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GameCoverArt(
    game: Game,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onCoverError: (() -> Unit)? = null,
    // A shape-specific asset to try first, such as a portrait capsule for a narrow tile.
    preferredUrl: String? = null,
) {
    val platformContext = LocalPlatformContext.current
    val candidateUrls = remember(game.coverUrl, game.steamAppId, preferredUrl) {
        buildList {
            preferredUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            game.coverUrl?.let { add(it) }
            game.steamAppId?.let { appId ->
                add("https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/header.jpg")
                add("https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/capsule_616x353.jpg")
                add("https://cdn.akamai.steamstatic.com/steam/apps/$appId/header.jpg")
                add("https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/header.jpg")
                add("https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/library_600x900.jpg")
            }
        }.distinct()
    }

    var urlIndex by remember(candidateUrls) { mutableStateOf(0) }
    var reportedFailure by remember(candidateUrls) { mutableStateOf(false) }
    val currentUrl = candidateUrls.getOrNull(urlIndex)
    // A tile that is fetching says so: a cover arrives a moment after the sync, and a blank tile
    // in that moment reads as broken rather than loading.
    var isLoading by remember(currentUrl) { mutableStateOf(currentUrl != null) }

    val request = remember(currentUrl, platformContext) {
        currentUrl?.let { url ->
            ImageRequest.Builder(platformContext)
                .data(url)
                .crossfade(true)
                .build()
        }
    }

    val containerColor = when (game.platforms.firstOrNull()) {
        GamePlatform.STEAM -> MaterialTheme.colorScheme.primaryContainer
        GamePlatform.GOG -> MaterialTheme.colorScheme.tertiaryContainer
        GamePlatform.EPIC -> MaterialTheme.colorScheme.secondaryContainer
        GamePlatform.EA -> MaterialTheme.colorScheme.primaryContainer
        GamePlatform.UBISOFT -> MaterialTheme.colorScheme.secondaryContainer
        null -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = when (game.platforms.firstOrNull()) {
        GamePlatform.STEAM -> MaterialTheme.colorScheme.onPrimaryContainer
        GamePlatform.GOG -> MaterialTheme.colorScheme.onTertiaryContainer
        GamePlatform.EPIC -> MaterialTheme.colorScheme.onSecondaryContainer
        GamePlatform.EA -> MaterialTheme.colorScheme.onPrimaryContainer
        GamePlatform.UBISOFT -> MaterialTheme.colorScheme.onSecondaryContainer
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(
                    containerColor,
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        // Fallback artwork shown while loading or when offline/in preview
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 8.dp),
        ) {
            Surface(
                modifier = Modifier.size(if (compact) 34.dp else 56.dp),
                shape = if (game.isPerfected) {
                    MaterialShapes.VerySunny.toShape()
                } else {
                    MaterialShapes.Cookie7Sided.toShape()
                },
                color = contentColor.copy(alpha = 0.14f),
                contentColor = contentColor,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!game.iconUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = game.iconUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(if (compact) 22.dp else 34.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            modifier = Modifier.size(if (compact) 18.dp else 28.dp),
                        )
                    }
                }
            }
            if (!compact) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (compact) 6.dp else 12.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(if (compact) 14.dp else 18.dp),
                    strokeWidth = 2.dp,
                    color = contentColor.copy(alpha = 0.7f),
                )
            }
        }

        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = "${game.title} cover art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onState = { state ->
                    isLoading = state is AsyncImagePainter.State.Loading
                    if (state is AsyncImagePainter.State.Error) {
                        if (urlIndex < candidateUrls.lastIndex) {
                            urlIndex++
                        } else if (!reportedFailure) {
                            // Every deterministic candidate is dead. Let the caller look the
                            // real asset up once instead of leaving a placeholder behind.
                            reportedFailure = true
                            onCoverError?.invoke()
                        }
                    }
                },
            )
        }
    }
}

/** Tall enough that the wave's amplitude stays inside the measured layout. */
private val WAVE_BOX_HEIGHT = 24.dp

/**
 * The shape of the wide header art itself: Steam's header is 460x215, and every service's wide
 * banner is close to it. The box takes that ratio so the picture arrives complete, edge to edge,
 * instead of being cropped to a shape it was never drawn for.
 */
private const val WIDE_ART_ASPECT = 460f / 215f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveGameCard(
    game: Game,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCoverError: () -> Unit = {},
) {
    val animatedProgress by animateFloatAsState(
        targetValue = game.achievementProgress,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    )
    val cardColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    )
    val density = LocalDensity.current
    val strokePx = with(density) { 4.5.dp.toPx() }
    val trackStrokePx = with(density) { 4.dp.toPx() }
    // The figure on the right already carries the counts, so this side never repeats them.
    val achievementLabel = if (game.isPerfected) "100% Mastered" else "Achievements"

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = cardColor,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Editorial: the art carries the title, the service and what the account did with the
            // game, so nothing below it repeats any of that. Everything under the image is one
            // fact, on the same 20dp gutter the text above it uses.
            // The box follows the art, not the other way round: the wide header's own ratio, so the
            // picture is complete. Art that arrives in another ratio is fitted inside the box and
            // letterboxed against the card, never cropped and never stretched.
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(WIDE_ART_ASPECT)) {
                GameCoverArt(
                    game = game,
                    modifier = Modifier.fillMaxSize(),
                    compact = false,
                    onCoverError = onCoverError,
                )
                // The scrim is what makes white text readable on any art: clear at the top, deep
                // enough at the bottom that the title never sits on raw artwork.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.42f to Color.Black.copy(alpha = 0.08f),
                                0.62f to Color.Black.copy(alpha = 0.52f),
                                0.82f to Color.Black.copy(alpha = 0.84f),
                                1f to Color.Black.copy(alpha = 0.95f),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
                ) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        game.platforms.forEach { platform ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            ) {
                                Text(
                                    text = platform.shortName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (showsPlaytime(game)) {
                            Text(
                                text = "${game.formattedPlaytime} played",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.92f),
                            )
                        }
                        if (showsPlaytime(game) && game.lastPlayedLabel.isNotBlank()) {
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.5f),
                            )
                            Text(
                                text = game.lastPlayedLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (hasAchievementFigure(game) ||
                (showsAchievements(game) && achievementsLine(game).isNotBlank())
            ) {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            ) {
                if (hasAchievementFigure(game)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (game.isPerfected) {
                                    Icons.Rounded.AutoAwesome
                                } else {
                                    Icons.Rounded.EmojiEvents
                                },
                                contentDescription = null,
                                tint = if (game.isPerfected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = achievementLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (game.isPerfected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }

                        Text(
                            text = achievementFigureLabel(game),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = if (game.isPerfected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }

                    // The wave draws past its own box, so it is held inside one and the padding
                    // below the row is real space rather than a gap the wave eats.
                    Box(
                        modifier = Modifier.fillMaxWidth().height(WAVE_BOX_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) {
                        LinearWavyProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth().height(11.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                            trackStroke = Stroke(width = trackStrokePx, cap = StrokeCap.Round),
                            amplitude = { p -> if (p > 0f && p < 1f) 0.5f else 0f },
                            wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
                            // No stop dot: it reads as a stray full stop at the end of the track.
                            stopSize = 0.dp,
                        )
                    }
                } else if (showsAchievements(game) && achievementsLine(game).isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = achievementsLine(game),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CompactGameRow(
    game: Game,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCoverError: () -> Unit = {},
) {
    val animatedProgress by animateFloatAsState(
        targetValue = game.achievementProgress,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    )
    val density = LocalDensity.current
    val strokePx = with(density) { 3.5.dp.toPx() }
    val trackStrokePx = with(density) { 3.dp.toPx() }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GameCoverArt(
                game = game,
                compact = true,
                modifier = Modifier
                    .width(136.dp)
                    .height(84.dp)
                    .clip(MaterialTheme.shapes.medium),
                onCoverError = onCoverError,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    game.platforms.forEach { platform ->
                        PlatformBadge(platform = platform, compact = true)
                    }
                    if (showsPlaytime(game)) {
                        Text(
                            text = game.formattedPlaytime,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                if (showsAchievements(game) && game.totalAchievementsCount == 0 &&
                    game.unlockedAchievementsOverride != null
                ) {
                    Text(
                        text = achievementsLine(game),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (hasAchievementFigure(game)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (game.isPerfected) "Mastered" else "Achievements",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (game.isPerfected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = achievementFigureLabel(game),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (game.isPerfected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }

                        LinearWavyProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                            trackStroke = Stroke(width = trackStrokePx, cap = StrokeCap.Round),
                            amplitude = { p -> if (p > 0f && p < 1f) 0.4f else 0f },
                            wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
                        )
                    }
                } else if (showsAchievements(game)) {
                    // Only a service that does report achievements gets to say a game has none.
                    Text(
                        text = noAchievementsLabel(game),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    )
                }
            }
        }
    }
}

/**
 * Half-width card for the grid: a portrait cover, the title, the service badge, the playtime and a
 * bare achievement count. A game with no art or no figures keeps the same shape and shows less.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GridGameCard(
    game: Game,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCoverError: () -> Unit = {},
) {
    val metadataTextStyle = MaterialTheme.typography.labelMedium
    val metadataLineHeight = with(LocalDensity.current) { metadataTextStyle.lineHeight.toDp() }
    // Both slots have the same height whether filled or empty, including at larger text sizes.
    val badgeRowHeight = maxOf(18.dp, metadataLineHeight)
    val achievementRowHeight = maxOf(13.dp, metadataLineHeight)
    val achievementLabel = compactAchievementLabel(game)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f),
            ) {
                GameCoverArt(
                    game = game,
                    modifier = Modifier.fillMaxSize(),
                    compact = true,
                    onCoverError = onCoverError,
                    // A genuine portrait capsule where the service has one, cropped wide art only
                    // as the fallback.
                    preferredUrl = game.portraitArtUrl,
                )
            }

            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Two lines are always reserved, so a short title and a long one still leave the
                // badge and the pill on the same line across the row.
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().height(badgeRowHeight),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    game.platforms.forEach { platform ->
                        PlatformBadge(platform = platform, compact = true)
                    }
                    if (showsPlaytime(game)) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = game.formattedPlaytime,
                            style = metadataTextStyle.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                // An empty slot aligns the bottom edge without inventing an achievement figure.
                Row(
                    modifier = Modifier.fillMaxWidth().height(achievementRowHeight),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (achievementLabel.isNotBlank()) {
                        Icon(
                            imageVector = if (game.isPerfected) {
                                Icons.Rounded.AutoAwesome
                            } else {
                                Icons.Rounded.EmojiEvents
                            },
                            contentDescription = null,
                            tint = if (game.isPerfected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = achievementLabel,
                            style = metadataTextStyle,
                            color = if (game.isPerfected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
