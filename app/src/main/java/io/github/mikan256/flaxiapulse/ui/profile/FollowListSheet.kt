package io.github.mikan256.flaxiapulse.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mikan256.flaxiapulse.R
import io.github.mikan256.flaxiapulse.data.api.User
import io.github.mikan256.flaxiapulse.ui.components.EmptyState
import io.github.mikan256.flaxiapulse.ui.components.ErrorState
import io.github.mikan256.flaxiapulse.ui.components.FlaxiaPillShape
import io.github.mikan256.flaxiapulse.ui.components.InlineError
import io.github.mikan256.flaxiapulse.ui.components.LoadingState
import io.github.mikan256.flaxiapulse.ui.components.PillTabRow
import io.github.mikan256.flaxiapulse.ui.components.UserAvatar
import io.github.mikan256.flaxiapulse.ui.components.UserIdentityRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileFollowListSheet(
    kind: ProfileFollowListKind,
    users: List<User>,
    isLoading: Boolean,
    error: String?,
    actionError: String?,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    loadMoreError: String?,
    pendingUsernames: Set<String>,
    currentUsername: String?,
    onSelectKind: (ProfileFollowListKind) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleFollow: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tabLabels = listOf(
        stringResource(R.string.profile_follow_list_tab_following),
        stringResource(R.string.profile_follow_list_tab_followers),
    )
    val selectedIndex = if (kind == ProfileFollowListKind.FOLLOWING) 0 else 1
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(bottom = 16.dp),
        ) {
            PillTabRow(
                labels = tabLabels,
                selectedIndex = selectedIndex,
                onSelect = { index ->
                    val nextKind = if (index == 0) {
                        ProfileFollowListKind.FOLLOWING
                    } else {
                        ProfileFollowListKind.FOLLOWERS
                    }
                    if (nextKind != kind) onSelectKind(nextKind)
                },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (actionError != null) {
                Spacer(Modifier.height(10.dp))
                InlineError(
                    message = actionError,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when {
                    isLoading && users.isEmpty() -> LoadingState()
                    error != null && users.isEmpty() -> ErrorState(
                        message = error,
                        onRetry = onRetry,
                    )
                    users.isEmpty() -> EmptyState(
                        text = stringResource(
                            if (kind == ProfileFollowListKind.FOLLOWING) {
                                R.string.profile_follow_list_empty_following
                            } else {
                                R.string.profile_follow_list_empty_followers
                            },
                        ),
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 20.dp),
                    ) {
                        items(users, key = { it.id.ifBlank { it.username } }) { account ->
                            val showFollowButton = currentUsername.isNullOrBlank() ||
                                !currentUsername.equals(account.username, ignoreCase = true)
                            FollowListRow(
                                user = account,
                                showFollowButton = showFollowButton,
                                isPending = pendingUsernames.contains(account.username),
                                onOpenProfile = { onOpenProfile(account.username) },
                                onToggleFollow = { onToggleFollow(account.username) },
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(start = 80.dp),
                            )
                        }
                        if (isLoadingMore) {
                            item(key = "follow_list_loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        } else if (loadMoreError != null) {
                            item(key = "follow_list_load_more_error") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    InlineError(loadMoreError)
                                    TextButton(onClick = onLoadMore) {
                                        Text(stringResource(R.string.action_retry))
                                    }
                                }
                            }
                        } else if (hasMore) {
                            item(key = "follow_list_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadMore,
                                        shape = FlaxiaPillShape,
                                        modifier = Modifier.heightIn(min = 40.dp),
                                    ) {
                                        Text(stringResource(R.string.profile_follow_list_load_more))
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
private fun FollowListRow(
    user: User,
    showFollowButton: Boolean,
    isPending: Boolean,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpenProfile)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(
            avatarKey = user.avatarKey,
            username = user.username,
            displayName = user.displayName,
            size = 48.dp,
            badgeType = user.badgeType,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            UserIdentityRow(
                displayName = user.displayName,
                username = user.username,
                nameColor = user.nameColor,
                badgeType = user.badgeType,
                titleName = user.titleName,
                titleNameJa = user.titleNameJa,
                nameStyle = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showFollowButton && user.username.isNotBlank()) {
            Spacer(Modifier.width(10.dp))
            FollowListToggleButton(
                isFollowing = user.isFollowing == true,
                isPending = isPending,
                onClick = onToggleFollow,
            )
        }
    }
}

@Composable
private fun FollowListToggleButton(
    isFollowing: Boolean,
    isPending: Boolean,
    onClick: () -> Unit,
) {
    val pendingLabel = stringResource(R.string.profile_follow_pending)
    val buttonModifier = Modifier
        .heightIn(min = 36.dp)
        .then(
            if (isPending) {
                Modifier.semantics { contentDescription = pendingLabel }
            } else {
                Modifier
            },
        )
    val contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
    when {
        isPending -> OutlinedButton(
            onClick = {},
            enabled = false,
            shape = FlaxiaPillShape,
            contentPadding = contentPadding,
            modifier = buttonModifier,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        isFollowing -> OutlinedButton(
            onClick = onClick,
            shape = FlaxiaPillShape,
            contentPadding = contentPadding,
            modifier = buttonModifier,
        ) {
            Text(
                text = stringResource(R.string.action_following),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        else -> Button(
            onClick = onClick,
            shape = FlaxiaPillShape,
            contentPadding = contentPadding,
            modifier = buttonModifier,
        ) {
            Text(
                text = stringResource(R.string.action_follow),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
