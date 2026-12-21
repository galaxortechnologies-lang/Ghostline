package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.crypto.CryptoVault
import com.example.ui.components.CryptoBadge
import com.example.ui.components.NumericPinPad
import com.example.ui.components.PinDotsRow

@Composable
fun AppLockScreen(
    title: String = "Vault Locked",
    subtitle: String = "Enter your passcode to decrypt local session keys.",
    lockMethod: CryptoVault.LockMethod,
    panicTriggered: Boolean = false,
    errorMessage: String? = null,
    lockoutRemainingSeconds: Long = 0L,
    neutralMode: Boolean = false,
    onUnlock: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    val lockedOut = lockoutRemainingSeconds > 0L
    val expectedLen = when (lockMethod) {
        CryptoVault.LockMethod.PIN_4 -> 4
        CryptoVault.LockMethod.PIN_6 -> 6
        CryptoVault.LockMethod.PIN_CUSTOM -> 8
        CryptoVault.LockMethod.PASSWORD -> 8
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (panicTriggered) {
                    CryptoBadge(
                        text = "PANIC LOCK ACTIVE · KEYS ZEROED",
                        icon = Icons.Filled.Warning,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(14.dp))
                }
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Locked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (neutralMode) "Protected Access" else title,
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (lockedOut) "Too many attempts. Try again in ${lockoutRemainingSeconds}s."
                    else subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (lockedOut) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (lockMethod.numericOnly) {
                    PinDotsRow(
                        length = expectedLen,
                        filled = input.length,
                        errorState = errorMessage != null || lockedOut
                    )
                } else {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        enabled = !lockedOut,
                        label = { Text("Enter password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("unlock_password_input")
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (errorMessage != null && !lockedOut) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Spacer(Modifier.height(18.dp))
                }
            }

            if (lockMethod.numericOnly) {
                NumericPinPad(
                    enabled = !lockedOut,
                    onDigit = { d ->
                        if (input.length < expectedLen) {
                            input += d
                            if (input.length == expectedLen) {
                                val attempt = input
                                input = ""
                                onUnlock(attempt)
                            }
                        }
                    },
                    onBackspace = { if (input.isNotEmpty()) input = input.dropLast(1) },
                    onSubmit = {
                        if (input.isNotEmpty()) {
                            val attempt = input
                            input = ""
                            onUnlock(attempt)
                        }
                    }
                )
            } else {
                Button(
                    onClick = {
                        val attempt = input
                        input = ""
                        onUnlock(attempt)
                    },
                    enabled = !lockedOut && input.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("unlock_submit_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Unlock Vault")
                }
            }
        }
    }
}
