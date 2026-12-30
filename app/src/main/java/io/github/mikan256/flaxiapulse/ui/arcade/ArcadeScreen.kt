package io.github.mikan256.flaxiapulse.ui.arcade

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.ArcadeGame
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.util.MediaUrls

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArcadeScreen(
    viewModel: ArcadeViewModel,
    onOpenGame: (String) -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.arcade_title)) },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.arcade_refresh),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                (uiState.isLoading || uiState.isRefreshing) && uiState.games.isEmpty() -> {
                    LoadingState()
                }
                uiState.error != null && uiState.games.isEmpty() -> {
                    ErrorState(
                        message = uiState.error.orEmpty(),
                        onRetry = viewModel::load,
                    )
                }
                uiState.games.isEmpty() -> {
                    EmptyState(stringResource(R.string.arcade_empty))
                }
                else -> {
                    val gridState = rememberLazyGridState()
                    val shouldLoadMore by remember(
                        uiState.hasMore,
                        uiState.isLoadingMore,
                        uiState.games.size,
                        uiState.nextOffset,
                        uiState.nextToken,
                    ) {
                        derivedStateOf {
                            val info = gridState.layoutInfo
                            val total = info.totalItemsCount
                            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                            uiState.hasMore &&
                                !uiState.isLoadingMore &&
                                uiState.games.isNotEmpty() &&
                                total > 0 &&
                                lastVisible >= uiState.games.size - 4
                        }
                    }
                    LaunchedEffect(
                        shouldLoadMore,
                        uiState.games.size,
                        uiState.nextOffset,
                        uiState.nextToken,
                    ) {
                        if (shouldLoadMore) {
                            viewModel.loadMore()
                        }
                    }
                    if (uiState.isRefreshing) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter),
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            count = uiState.games.size,
                            key = { index ->
                                val game = uiState.games[index]
                                game.postId.ifBlank { game.id }.ifBlank { "game_$index" }
                            },
                        ) { index ->
                            val game = uiState.games[index]
                            val effectiveId = game.postId.ifBlank { game.id }
                            GameCard(
                                game = game,
                                canOpen = effectiveId.isNotBlank(),
                                onOpenGame = { if (effectiveId.isNotBlank()) onOpenGame(effectiveId) },
                                onOpenThread = { if (effectiveId.isNotBlank()) onOpenThread(effectiveId) },
                                onOpenProfile = { onOpenProfile(game.username) },
                            )
                        }
                        item(
                            key = "arcade_footer",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            when {
                                uiState.isLoadingMore -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                }
                                !uiState.hasMore -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.arcade_end),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameCard(
    game: ArcadeGame,
    canOpen: Boolean,
    onOpenGame: () -> Unit,
    onOpenThread: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbnailUrl = remember(game.thumbnailKey) {
        MediaUrls.thumbnailUrl(game.thumbnailKey)
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = canOpen, onClick = onOpenGame),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arcade),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
                if (thumbnailUrl != null) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = stringResource(R.string.content_game_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = game.title.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.arcade_game_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = game.username.isNotBlank()) {
                            onOpenProfile()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(
                        avatarKey = game.avatarKey,
                        username = game.username,
                        displayName = game.displayName,
                        size = 22.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = game.displayName?.takeIf { it.isNotBlank() } ?: game.username,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.size(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_favorite),
                        contentDescription = stringResource(R.string.action_fresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = game.freshCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(10.dp))
                    Row(
                        modifier = Modifier.clickable(enabled = canOpen, onClick = onOpenThread),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_reply),
                            contentDescription = stringResource(R.string.arcade_comments),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = game.replyCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
