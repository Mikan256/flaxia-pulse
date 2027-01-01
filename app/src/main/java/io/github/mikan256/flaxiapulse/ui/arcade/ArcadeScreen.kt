package io.github.mikan256.flaxiapulse.ui.arcade

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.mikan256.flaxiapulse.FlaxiaPulseApp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.ArcadeGame
import io.github.mikan256.flaxiapulse.data.repository.PostRepository
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaDialogShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaInputShape
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.copyToClipboard
import io.github.mikan256.flaxiapulse.ui.components.sharePostExternally
import io.github.mikan256.flaxiapulse.ui.theme.FreshActiveDark
import io.github.mikan256.flaxiapulse.util.MediaUrls
import io.github.mikan256.flaxiapulse.util.TimeFormat
import io.github.mikan256.flaxiapulse.util.arcadeUrl
import io.github.mikan256.flaxiapulse.util.formatCount
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

// Edge-only swipe surfaces. The center of the page is the live WebView and keeps all touches.
private val TOP_SWIPE_ZONE_HEIGHT = 76.dp
private val BOTTOM_SWIPE_ZONE_HEIGHT = 84.dp
private val BOTTOM_SCRIM_HEIGHT = 190.dp
private val COMPACT_VERTICAL_HEIGHT_THRESHOLD = 520.dp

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
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val postRepository = remember(context) {
        (context.applicationContext as FlaxiaPulseApp).container.postRepository
    }

    // Hoisted so the Scaffold chrome can hide while the active page's WebView simply relayouts
    // (no WebView recreation / game reload on entering fullscreen).
    var fullscreenGameId by remember { mutableStateOf<String?>(null) }
    val isFullscreen = fullscreenGameId != null

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (!isFullscreen) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arcade),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.arcade_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = { if (!isFullscreen) bottomBar() },
    ) { padding ->
        Box(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
            } else {
                Modifier
                    .padding(padding)
                    .fillMaxSize()
            },
        ) {
            when {
                uiState.isLoading && uiState.games.isEmpty() -> {
                    LoadingState()
                }
                uiState.error != null && uiState.games.isEmpty() -> {
                    ArcadePullRefreshState(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = viewModel::refresh,
                    ) {
                        ErrorState(
                            message = uiState.error.orEmpty(),
                            onRetry = viewModel::load,
                        )
                    }
                }
                uiState.games.isEmpty() -> {
                    ArcadePullRefreshState(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = viewModel::refresh,
                    ) {
                        EmptyState(stringResource(R.string.arcade_empty))
                    }
                }
                else -> {
                    ArcadeFeed(
                        viewModel = viewModel,
                        uiState = uiState,
                        postRepository = postRepository,
                        fullscreenGameId = fullscreenGameId,
                        onEnterFullscreen = { fullscreenGameId = it },
                        onExitFullscreen = { fullscreenGameId = null },
                        onOpenGame = onOpenGame,
                        onOpenThread = onOpenThread,
                        onOpenProfile = onOpenProfile,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ArcadeFeed(
    viewModel: ArcadeViewModel,
    uiState: ArcadeUiState,
    postRepository: PostRepository,
    fullscreenGameId: String?,
    onEnterFullscreen: (String) -> Unit,
    onExitFullscreen: () -> Unit,
    onOpenGame: (String) -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val games = uiState.games
    val pagerState = rememberPagerState(pageCount = { games.size })
    val scope = rememberCoroutineScope()
    val firstGameId = games.firstOrNull()?.let { effectiveGameId(it) }.orEmpty()

    LaunchedEffect(firstGameId, uiState.isRecommended, uiState.isRefreshing) {
        if (!uiState.isRefreshing && games.isNotEmpty() && pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    // Fullscreen is a per-page presentation mode; any settled page change exits it.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { onExitFullscreen() }
    }

    LaunchedEffect(pagerState, games.size, uiState.hasMore, uiState.isLoadingMore, uiState.error) {
        if (!uiState.hasMore || uiState.isLoadingMore || uiState.error != null) {
            return@LaunchedEffect
        }
        val threshold = (games.size - 3).coerceAtLeast(0)
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (page >= threshold) {
                    viewModel.loadMore()
                }
            }
    }

    // One player state for the settled active game. The WebView itself is mounted inside the
    // active page and disposed when the page becomes inactive.
    val activePage = pagerState.currentPage
    val activeGame = games.getOrNull(activePage)
    val activePostId = activeGame?.let { effectiveGameId(it) }.orEmpty()
    val playerState = rememberGamePlayerState(activePostId, postRepository)

    val animateToPage: (Int) -> Unit = { target ->
        val lastIndex = games.lastIndex.coerceAtLeast(0)
        val clamped = target.coerceIn(0, lastIndex)
        if (clamped != pagerState.currentPage) {
            scope.launch { pagerState.animateScrollToPage(clamped) }
        }
    }
    val onSwipeNext: () -> Unit = { animateToPage(pagerState.currentPage + 1) }
    val onSwipePrevious: () -> Unit = { animateToPage(pagerState.currentPage - 1) }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = {
                if (pagerState.currentPage == 0) viewModel.refresh()
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // Fullscreen is an immersive, single-game session: disable swipe paging so
                // vertical drags stay inside the game until the user exits with back.
                userScrollEnabled = fullscreenGameId == null,
                beyondViewportPageCount = 1,
                key = { index ->
                    games.getOrNull(index)?.let { effectiveGameId(it) }.orEmpty()
                        .ifBlank { "arcade_page_$index" }
                },
            ) { page ->
                val game = games.getOrNull(page) ?: return@VerticalPager
                val effectiveId = effectiveGameId(game)
                val isActive = page == activePage
                ArcadeGamePage(
                    game = game,
                    isActive = isActive,
                    isFullscreen = fullscreenGameId != null && fullscreenGameId == effectiveId,
                    playerState = if (isActive) playerState else null,
                    showSwipeHint = page == 0 && games.size > 1,
                    onPlay = {
                        if (effectiveId.isNotBlank()) onOpenGame(effectiveId)
                    },
                    onOpenThread = {
                        if (effectiveId.isNotBlank()) onOpenThread(effectiveId)
                    },
                    onOpenProfile = {
                        if (game.username.isNotBlank()) onOpenProfile(game.username)
                    },
                    onToggleFresh = { viewModel.toggleFresh(game) },
                    onToggleBookmark = { viewModel.toggleBookmark(game) },
                    onSwipeNext = onSwipeNext,
                    onSwipePrevious = onSwipePrevious,
                    onEnterFullscreen = {
                        if (effectiveId.isNotBlank()) onEnterFullscreen(effectiveId)
                    },
                    onExitFullscreen = onExitFullscreen,
                )
            }
        }

        if (uiState.isLoadingMore) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
                shape = FlaxiaPillShape,
                color = Color.Black.copy(alpha = 0.45f),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            }
        }

        val showEndBadge by remember(pagerState, games, uiState.hasMore) {
            derivedStateOf {
                !uiState.hasMore && games.isNotEmpty() && pagerState.currentPage == games.lastIndex
            }
        }
        if (showEndBadge) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp),
                shape = FlaxiaPillShape,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
            ) {
                Text(
                    text = stringResource(R.string.arcade_end),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ArcadeGamePage(
    game: ArcadeGame,
    isActive: Boolean,
    isFullscreen: Boolean,
    playerState: GamePlayerState?,
    showSwipeHint: Boolean,
    onPlay: () -> Unit,
    onOpenThread: () -> Unit,
    onOpenProfile: () -> Unit,
    onToggleFresh: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
) {
    val effectiveId = effectiveGameId(game)
    val canOpen = effectiveId.isNotBlank()
    var showShareDialog by remember { mutableStateOf(false) }
    var shareImageFile by remember { mutableStateOf<java.io.File?>(null) }
    var captureBusy by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var playerWindowRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
    val shareContext = LocalContext.current
    val shareScope = rememberCoroutineScope()
    val capturingToast = stringResource(R.string.arcade_share_capturing)
    val thumbnailUrl = remember(game.thumbnailKey) { MediaUrls.thumbnailUrl(game.thumbnailKey) }
    val playLabel = stringResource(R.string.arcade_play)
    val shareLabel = stringResource(R.string.arcade_share)
    val freshContentDescription = stringResource(
        R.string.arcade_content_fresh,
        formatCount(game.freshCount),
    )
    val bookmarkContentDescription = stringResource(
        R.string.arcade_content_bookmark,
        formatCount(game.bookmarkCount),
    )
    val commentsContentDescription = stringResource(
        R.string.arcade_content_comments,
        formatCount(game.replyCount),
    )
    val swipeHint = stringResource(R.string.arcade_swipe_hint)
    val gameTitleFallback = stringResource(R.string.arcade_game_title)
    val backgroundInteraction = remember { MutableInteractionSource() }
    val createdAtLabel = remember(game.createdAt) {
        if (game.createdAt.isBlank()) "" else TimeFormat.relative(game.createdAt)
    }
    val typeLabel = remember(game.type) {
        game.type?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()
    }

    val onShareArcade: () -> Unit = {
        if (!captureBusy) {
            captureBusy = true
            capturing = true
            Toast.makeText(shareContext, capturingToast, Toast.LENGTH_SHORT).show()
            shareScope.launch {
                // Let the overlay chrome disappear and a frame be drawn before PixelCopy.
                kotlinx.coroutines.delay(280)
                val activity = shareContext.findArcadeActivity()
                val window = activity?.window
                val rect = playerWindowRect
                val file = if (window != null && rect != null && rect.width() > 0 && rect.height() > 0) {
                    ArcadeShareCapture.captureAndBuildCard(
                        context = shareContext,
                        window = window,
                        sourceRect = rect,
                        title = game.title,
                        username = game.username,
                        gameId = effectiveId,
                    )
                } else {
                    null
                }
                shareImageFile = file
                capturing = false
                captureBusy = false
                showShareDialog = true
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val b = coordinates.boundsInWindow()
                playerWindowRect = android.graphics.Rect(
                    b.left.toInt(),
                    b.top.toInt(),
                    b.right.toInt(),
                    b.bottom.toInt(),
                )
            },
    ) {
        val configuration = LocalConfiguration.current
        val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val compactHeight = isLandscape || maxHeight < COMPACT_VERTICAL_HEIGHT_THRESHOLD
        val topSwipeZoneHeight = if (compactHeight) 58.dp else TOP_SWIPE_ZONE_HEIGHT
        val bottomSwipeZoneHeight = if (compactHeight) 68.dp else BOTTOM_SWIPE_ZONE_HEIGHT
        val bottomScrimHeight = if (compactHeight) 150.dp else BOTTOM_SCRIM_HEIGHT
        val infoStartPadding = if (compactHeight) 16.dp else 20.dp
        val infoBottomPadding = if (compactHeight) 12.dp else 20.dp
        val infoEndPadding = if (isLandscape) 12.dp else 84.dp
        val railEndPadding = if (compactHeight) 8.dp else 12.dp
        val railSpacing = if (compactHeight) 8.dp else 14.dp
        val railMaxHeight = maxHeight - if (compactHeight) 8.dp else 16.dp

        // ---- Media: live inline player for the settled page, thumbnail otherwise ----
        if (isActive && playerState != null && canOpen) {
            GamePlayerWebContent(
                state = playerState,
                modifier = Modifier.fillMaxSize(),
                webBackEnabled = !isFullscreen,
            )
        } else {
            ArcadeThumbnailBackground(
                game = game,
                thumbnailUrl = thumbnailUrl,
                canOpen = canOpen,
                interactionSource = backgroundInteraction,
                onPlay = onPlay,
            )
        }

        if (!isFullscreen && !capturing) {
            // ---- Top edge swipe zone (the center WebView is never covered) ----
            ArcadeSwipeScrim(
                onNext = onSwipeNext,
                onPrevious = onSwipePrevious,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topSwipeZoneHeight)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.32f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.42f)),
                )
            }

            // ---- Bottom legibility scrim (visual only) ----
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomScrimHeight)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.45f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Black.copy(alpha = 0.84f),
                            ),
                        ),
                    ),
            )

            // ---- Bottom edge swipe zone (~84dp); title/author overlay sits above it ----
            ArcadeSwipeScrim(
                onNext = onSwipeNext,
                onPrevious = onSwipePrevious,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomSwipeZoneHeight),
            )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(if (isLandscape) 0.68f else 1f)
                        .padding(
                            start = infoStartPadding,
                            end = infoEndPadding,
                            bottom = infoBottomPadding,
                        ),
                ) {
                    if (showSwipeHint) {
                        Row(
                            modifier = Modifier.padding(bottom = if (compactHeight) 8.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = swipeHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    }
                    Text(
                        text = game.title.takeIf { it.isNotBlank() } ?: gameTitleFallback,
                        style = if (compactHeight) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.headlineSmall
                        },
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(if (compactHeight) 8.dp else 10.dp))
                    Row(
                        modifier = Modifier
                            .clip(FlaxiaPillShape)
                            .clickable(
                                enabled = game.username.isNotBlank(),
                                role = Role.Button,
                                onClick = onOpenProfile,
                            )
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(
                            avatarKey = game.avatarKey,
                            username = game.username,
                            displayName = game.displayName,
                            size = if (compactHeight) 28.dp else 32.dp,
                            badgeType = game.badgeType,
                        )
                        Spacer(Modifier.width(8.dp))
                        val displayName = game.displayName?.takeIf { it.isNotBlank() }
                        val primaryName = displayName ?: game.username
                        val secondaryName = if (displayName != null && game.username.isNotBlank()) {
                            "@${game.username}"
                        } else {
                            null
                        }
                        Column {
                            if (primaryName.isNotBlank()) {
                                Text(
                                    text = primaryName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (secondaryName != null) {
                                Text(
                                    text = secondaryName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (createdAtLabel.isNotBlank() || typeLabel != null) {
                        Spacer(Modifier.height(if (compactHeight) 6.dp else 8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (createdAtLabel.isNotBlank()) {
                                Text(
                                    text = createdAtLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }
                            if (typeLabel != null) {
                                Surface(
                                    shape = FlaxiaPillShape,
                                    color = Color.Black.copy(alpha = 0.35f),
                                    contentColor = Color.White.copy(alpha = 0.88f),
                                ) {
                                    Text(
                                        text = typeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }

            // The center play affordance only remains on thumbnail (inactive) pages; the
            // active page plays inline automatically.
            if (!isActive) {
                Button(
                    onClick = onPlay,
                    enabled = canOpen,
                    shape = FlaxiaPillShape,
                    modifier = Modifier.align(Alignment.Center),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Black.copy(alpha = 0.45f),
                        contentColor = Color.White,
                        disabledContainerColor = Color.Black.copy(alpha = 0.25f),
                        disabledContentColor = Color.White.copy(alpha = 0.6f),
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 13.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = playLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // ---- Right action rail: player utilities + social actions ----
        // Lives outside the fullscreen scrim block so the exit-fullscreen control stays
        // reachable. Utility buttons sit at the top of this center-right rail, clear of the
        // game's own top header (save / fullscreen) buttons.
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .alpha(if (capturing) 0f else 1f)
                .padding(end = railEndPadding)
                .heightIn(max = railMaxHeight)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(railSpacing),
        ) {
            val player = playerState
            if (isActive && player != null && canOpen) {
                ArcadeUtilityRailGroup(
                    state = player,
                    isFullscreen = isFullscreen,
                    compact = compactHeight,
                    onToggleFullscreen = {
                        if (isFullscreen) onExitFullscreen() else onEnterFullscreen()
                    },
                )
            }
            if (!isFullscreen) {
                ArcadeActionButton(
                    label = formatCount(game.freshCount),
                    onClick = onToggleFresh,
                    enabled = canOpen,
                    compact = compactHeight,
                    icon = {
                        Icon(
                            painter = painterResource(
                                if (game.isFreshed) R.drawable.ic_favorite_filled else R.drawable.ic_favorite,
                            ),
                            contentDescription = freshContentDescription,
                            tint = if (game.isFreshed) FreshActiveDark else Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                )
                ArcadeActionButton(
                    label = formatCount(game.replyCount),
                    onClick = onOpenThread,
                    enabled = canOpen,
                    compact = compactHeight,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_reply),
                            contentDescription = commentsContentDescription,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                )
                ArcadeActionButton(
                    label = formatCount(game.bookmarkCount),
                    onClick = onToggleBookmark,
                    enabled = canOpen,
                    compact = compactHeight,
                    icon = {
                        Icon(
                            painter = painterResource(
                                if (game.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                            ),
                            contentDescription = bookmarkContentDescription,
                            tint = if (game.isBookmarked) Color(0xFF4ADE80) else Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                )
                ArcadeActionButton(
                    label = shareLabel,
                    onClick = onShareArcade,
                    enabled = canOpen && !captureBusy,
                    compact = compactHeight,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                )
            }
        }

        // HTML5 video fullscreen / custom view stays topmost.
        if (isActive && playerState != null) {
            GamePlayerCustomViewOverlay(state = playerState)
        }

        if (showShareDialog) {
            ArcadeShareDialog(
                game = game,
                imageFile = shareImageFile,
                onDismiss = { showShareDialog = false },
            )
        }
    }
}

@Composable
private fun ArcadeThumbnailBackground(
    game: ArcadeGame,
    thumbnailUrl: String?,
    canOpen: Boolean,
    interactionSource: MutableInteractionSource,
    onPlay: () -> Unit,
) {
    val tapToPlayLabel = stringResource(R.string.arcade_tap_to_play)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = canOpen,
                onClickLabel = tapToPlayLabel,
                role = Role.Button,
                onClick = onPlay,
            ),
    ) {
        if (thumbnailUrl != null) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = stringResource(R.string.content_game_thumbnail),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.surfaceContainerLowest,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arcade),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                    modifier = Modifier.size(120.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 0.18f),
                            0.35f to Color.Black.copy(alpha = 0.10f),
                            0.60f to Color.Black.copy(alpha = 0.45f),
                            1f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
                ),
        )
    }
}

/**
 * Top/bottom margin gesture surface. Vertical drags are consumed here (so the parent
 * [VerticalPager] does not also drag) and settled on release into an animated page change.
 * The center game area is never wrapped by this and keeps all WebView touches.
 */
@Composable
private fun ArcadeSwipeScrim(
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val latestNext by rememberUpdatedState(onNext)
    val latestPrevious by rememberUpdatedState(onPrevious)
    Box(
        modifier = modifier.pointerInput(Unit) {
            val threshold = 56.dp.toPx()
            var totalDrag = 0f
            detectVerticalDragGestures(
                onDragStart = { totalDrag = 0f },
                onDragEnd = {
                    when {
                        totalDrag <= -threshold -> latestNext()
                        totalDrag >= threshold -> latestPrevious()
                    }
                    totalDrag = 0f
                },
                onDragCancel = { totalDrag = 0f },
            ) { change, dragAmount ->
                change.consume()
                totalDrag += dragAmount
            }
        },
        content = content,
    )
}

@Composable
private fun ArcadeActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.38f),
            contentColor = Color.White,
            modifier = Modifier
                .size(if (compact) 44.dp else 52.dp)
                .semantics { role = Role.Button },
        ) {
            Box(contentAlignment = Alignment.Center) {
                icon()
            }
        }
        Spacer(Modifier.height(if (compact) 3.dp else 4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArcadePullRefreshState(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable () -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item(key = "arcade_state") {
                Box(modifier = Modifier.fillParentMaxSize()) {
                    content()
                }
            }
        }
    }
}

private fun effectiveGameId(game: ArcadeGame): String =
    game.postId.ifBlank { game.id }

@Composable
private fun ArcadeShareDialog(
    game: ArcadeGame,
    imageFile: java.io.File?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val shareUrl = remember(game.postId, game.id) {
        arcadeUrl(effectiveGameId(game))
    }
    val shareText = remember(game.title) { game.title.trim() }
    val dialogTitle = stringResource(R.string.share_dialog_title)
    val shareSheetLabel = stringResource(R.string.share_dialog_share_sheet)
    val shareImageLabel = stringResource(R.string.arcade_share_image)
    val shareImageFailed = stringResource(R.string.arcade_share_image_failed)
    val copyLinkLabel = stringResource(R.string.share_dialog_copy_link)
    val copiedMessage = stringResource(R.string.share_dialog_link_copied)
    val copyFailedMessage = stringResource(R.string.share_dialog_copy_failed)
    val shareFailedMessage = stringResource(R.string.share_dialog_share_failed)
    var feedback by remember { mutableStateOf<String?>(null) }
    val shareImage: () -> Unit = {
        val file = imageFile
        feedback = if (file != null && ArcadeShareCapture.shareImage(context, file, "$shareText\n$shareUrl")) {
            null
        } else {
            shareImageFailed
        }
    }
    val dialogConfiguration = LocalConfiguration.current
    val dialogTextMaxHeight = dialogConfiguration.screenHeightDp.dp *
        if (dialogConfiguration.orientation == Configuration.ORIENTATION_LANDSCAPE) 0.52f else 0.68f

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 560.dp),
        title = {
            Text(
                text = dialogTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = dialogTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (shareText.isNotBlank()) {
                    Text(
                        text = shareText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = FlaxiaInputShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = shareUrl,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                imageFile?.let { file ->
                    AsyncImage(
                        model = file,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .clip(FlaxiaInputShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                }
                if (imageFile != null) {
                    Button(
                        onClick = shareImage,
                        shape = FlaxiaPillShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(shareImageLabel)
                    }
                }
                Button(
                    onClick = {
                        feedback = if (sharePostExternally(context, shareText, shareUrl)) {
                            null
                        } else {
                            shareFailedMessage
                        }
                    },
                    shape = FlaxiaPillShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(shareSheetLabel)
                }
                OutlinedButton(
                    onClick = {
                        val copied = copyToClipboard(context, dialogTitle, shareUrl)
                        feedback = if (copied) copiedMessage else copyFailedMessage
                    },
                    shape = FlaxiaPillShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(copyLinkLabel)
                }
                feedback?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
        shape = FlaxiaDialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
