package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CallSession
import com.example.ui.components.CryptoBadge
import com.example.ui.components.GhostAvatar
import kotlinx.coroutines.delay

@Composable
fun CallSignalingScreen(
    call: CallSession,
    currentUserId: String,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit
) {
    BackHandler { onEnd() }

    val isCaller = call.callerId == currentUserId
    val peerUsername = if (isCaller) call.calleeUsername else call.callerUsername
    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(false) }
    var cameraOff by remember { mutableStateOf(call.callType != "VIDEO") }
    var elapsedSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(call.status) {
        if (call.status == "ACCEPTED") {
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070C10))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CryptoBadge("E2EE CALL SIGNALING · ${call.callType}", Icons.Filled.Lock)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when (call.status) {
                        "RINGING" -> if (isCaller) "Calling…" else "Incoming ${call.callType.lowercase()} call"
                        "ACCEPTED" -> "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60)
                        "REJECTED" -> "Call declined"
                        else -> "Call ended"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GhostAvatar(peerUsername, size = 112.dp, highlightRing = true)
                Spacer(Modifier.height(20.dp))
                Text("@$peerUsername", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Live signaling is synced over authenticated Firestore.\nProduction audio/video media streaming requires a deployed WebRTC STUN/TURN (coturn) server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CallToggleButton(
                        icon = if (muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = if (muted) "Muted" else "Mute",
                        active = muted,
                        onClick = { muted = !muted }
                    )
                    CallToggleButton(
                        icon = if (cameraOff) Icons.Filled.VideocamOff else Icons.Filled.Videocam,
                        label = if (cameraOff) "Cam Off" else "Cam On",
                        active = !cameraOff,
                        onClick = { cameraOff = !cameraOff }
                    )
                    CallToggleButton(
                        icon = Icons.Filled.VolumeUp,
                        label = if (speaker) "Speaker" else "Earpiece",
                        active = speaker,
                        onClick = { speaker = !speaker }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isCaller && call.status == "RINGING") {
                        Surface(
                            modifier = Modifier.size(66.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            onClick = onAccept
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Call, contentDescription = "Accept call", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
                            }
                        }
                        Surface(
                            modifier = Modifier.size(66.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            onClick = onReject
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "Decline call", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.size(68.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            onClick = onEnd
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallToggleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            color = if (active) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.1f),
            onClick = onClick
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White)
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
    }
}
