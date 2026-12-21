package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BlockedUser
import com.example.data.model.FollowRequest
import com.example.data.model.FollowingEdge
import com.example.data.model.UserProfile
import com.example.ui.components.CryptoBadge
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.GhostAvatar
import com.example.ui.components.GlassCard

@Composable
fun SearchScreen(
    me: UserProfile,
    users: List<UserProfile>,
    following: List<FollowingEdge>,
    blocked: List<BlockedUser>,
    followRequests: List<FollowRequest>,
    onFollowOrRequest: (UserProfile) -> Unit,
    onUnfollow: (String) -> Unit,
    onBlock: (UserProfile) -> Unit,
    onStartChat: (UserProfile) -> Unit,
    onRespondRequest: (FollowRequest, Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val blockedIds = remember(blocked) { blocked.map { it.blockedId }.toSet() }
    val followingIds = remember(following) { following.map { it.targetId }.toSet() }

    val filtered = remember(users, query, blockedIds, me.userId) {
        val q = query.trim().lowercase().removePrefix("@")
        users.filter { u ->
            u.userId != me.userId && u.userId !in blockedIds &&
                (q.isEmpty() || u.username.contains(q) || u.displayName.lowercase().contains(q))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search @username or name") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("search_username_input")
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Only accounts with Discoverable enabled appear here. Emails & phone numbers are never searchable.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (followRequests.isNotEmpty()) {
            item {
                Text(
                    "Pending Follow Requests (${followRequests.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(followRequests, key = { it.requesterId }) { req ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            GhostAvatar(req.requesterDisplayName, size = 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(req.requesterDisplayName, style = MaterialTheme.typography.titleSmall)
                                Text("@${req.requesterUsername}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row {
                            IconButton(onClick = { onRespondRequest(req, true) }) {
                                Icon(Icons.Filled.Check, contentDescription = "Accept", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onRespondRequest(req, false) }) {
                                Icon(Icons.Filled.Close, contentDescription = "Decline", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                if (query.isBlank()) "Discoverable People" else "Search Results",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (filtered.isEmpty()) {
            item {
                EmptyVaultState(
                    icon = Icons.Filled.PersonSearch,
                    title = "No matching handles yet",
                    description = "When other Ghostline users create discoverable accounts, they will appear here for follow requests and encrypted messaging."
                )
            }
        } else {
            items(filtered, key = { it.userId }) { user ->
                val isFollowing = user.userId in followingIds
                GlassCard(modifier = Modifier.testTag("user_result_${user.username}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            GhostAvatar(user.displayName, user.photoBase64, size = 46.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (user.privateAccount) {
                                    Spacer(Modifier.height(3.dp))
                                    CryptoBadge("PRIVATE", Icons.Filled.Lock)
                                }
                            }
                        }
                        IconButton(onClick = { onBlock(user) }) {
                            Icon(Icons.Filled.Block, contentDescription = "Block @${user.username}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (user.bio.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(user.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isFollowing) {
                            OutlinedButton(
                                onClick = { onUnfollow(user.userId) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Following") }
                        } else {
                            Button(
                                onClick = { onFollowOrRequest(user) },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (user.privateAccount) "Request" else "Follow") }
                        }
                        OutlinedButton(
                            onClick = { onStartChat(user) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Message, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                            Text("Message")
                        }
                    }
                }
            }
        }
    }
}
