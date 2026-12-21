package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.crypto.CryptoVault
import com.example.ui.components.BrandWordmark
import com.example.ui.components.CryptoBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.NumericPinPad
import com.example.ui.components.PinDotsRow

@Composable
fun OnboardingScreen(
    onCreateLockComplete: (String, CryptoVault.LockMethod) -> Unit,
    onSkipLock: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0: Welcome, 1: Privacy Intro, 2: Create Lock

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (step == 0) {
            Image(
                painter = painterResource(id = R.drawable.img_onboarding_vault),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.65f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    IconButton(onClick = { step -= 1 }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                } else {
                    BrandWordmark()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .height(4.dp)
                                .width(if (idx == step) 26.dp else 10.dp)
                                .background(
                                    if (idx <= step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(4.dp)
                                )
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                label = "onboardingStep",
                modifier = Modifier.weight(1f)
            ) { current ->
                when (current) {
                    0 -> WelcomeStep(onContinue = { step = 1 })
                    1 -> PrivacyIntroStep(onContinue = { step = 2 })
                    else -> CreateAppLockStep(
                        onSave = onCreateLockComplete,
                        onSkip = onSkipLock
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep(onContinue: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.Start
    ) {
        CryptoBadge("END-TO-END ENCRYPTED · LOCAL-FIRST", Icons.Filled.EnhancedEncryption)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Private social messaging built on cryptography, not tracking.",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Connect through unique handles, follow requests, and 24-hour stories while every message envelope is encrypted on your device before leaving it.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("onboarding_get_started"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Get Started", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "No ads · No contact scraping · Zero broad storage permissions",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PrivacyIntroStep(onContinue: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "How Ghostline protects you",
                style = MaterialTheme.typography.headlineLarge
            )
            Text(
                text = "Realistic, verifiable security — no exaggerated anonymity claims.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))

            PrivacyPillarCard(
                icon = Icons.Filled.Key,
                title = "Real Key Hierarchy",
                body = "Your PIN unlocks a random 256-bit vault key via PBKDF2-HMAC-SHA256 (120,000 iterations) and AndroidKeyStore — your PIN is never used directly as an encryption key."
            )
            PrivacyPillarCard(
                icon = Icons.Filled.EnhancedEncryption,
                title = "True E2EE Envelopes",
                body = "Messages use EC P-256 ECDH + HKDF-SHA256 + AES-256-GCM. Only ciphertext and IV touch the server; private keys never leave your app sandbox."
            )
            PrivacyPillarCard(
                icon = Icons.Filled.CloudOff,
                title = "Local-First Sandbox",
                body = "Encrypted history, drafts, and per-chat locks stay in app-private storage. No READ_EXTERNAL_STORAGE or READ_MEDIA permissions required."
            )
            PrivacyPillarCard(
                icon = Icons.Filled.VisibilityOff,
                title = "Honest Infrastructure Trade-offs",
                body = "Unique handles, follow requests, offline message delivery, and call signaling require minimal server metadata (account IDs & timestamps)."
            )
        }

        Column(modifier = Modifier.padding(top = 18.dp)) {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_continue_lock"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Set Up App Lock", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PrivacyPillarCard(icon: ImageVector, title: String, body: String) {
    GlassCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CreateAppLockStep(
    onSave: (String, CryptoVault.LockMethod) -> Unit,
    onSkip: () -> Unit
) {
    var method by remember { mutableStateOf(CryptoVault.LockMethod.PIN_6) }
    var firstEntry by remember { mutableStateOf("") }
    var confirmEntry by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activeValue = if (confirming) confirmEntry else firstEntry
    val targetLen = when (method) {
        CryptoVault.LockMethod.PIN_4 -> 4
        CryptoVault.LockMethod.PIN_6 -> 6
        CryptoVault.LockMethod.PIN_CUSTOM -> 8
        CryptoVault.LockMethod.PASSWORD -> 8
    }

    fun submitNumeric() {
        errorMsg = null
        if (!confirming) {
            if (firstEntry.length < method.minLength) {
                errorMsg = "Enter at least ${method.minLength} digits."
                return
            }
            confirming = true
        } else {
            if (confirmEntry == firstEntry) {
                onSave(firstEntry, method)
            } else {
                errorMsg = "Passcodes did not match. Try again."
                confirmEntry = ""
                firstEntry = ""
                confirming = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (confirming) "Confirm your lock" else "Create local app lock",
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (confirming) "Re-enter to verify before sealing your vault key."
                else "Protected by PBKDF2-HMAC-SHA256 + escalating lockout delays.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))

            if (!confirming) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        CryptoVault.LockMethod.PIN_4 to "4-PIN",
                        CryptoVault.LockMethod.PIN_6 to "6-PIN",
                        CryptoVault.LockMethod.PASSWORD to "Password"
                    ).forEach { (m, label) ->
                        val selected = method == m
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable {
                                    method = m
                                    firstEntry = ""
                                    confirmEntry = ""
                                    errorMsg = null
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            if (method.numericOnly) {
                PinDotsRow(
                    length = targetLen,
                    filled = activeValue.length,
                    errorState = errorMsg != null
                )
            } else {
                OutlinedTextField(
                    value = activeValue,
                    onValueChange = { value ->
                        errorMsg = null
                        if (confirming) confirmEntry = value else firstEntry = value
                    },
                    label = { Text(if (confirming) "Confirm password" else "Strong password (8+ chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("lock_password_input")
                )
            }

            errorMsg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            if (method.numericOnly) {
                NumericPinPad(
                    onDigit = { digit ->
                        errorMsg = null
                        if (!confirming) {
                            if (firstEntry.length < targetLen) {
                                firstEntry += digit
                                if (firstEntry.length == targetLen) submitNumeric()
                            }
                        } else {
                            if (confirmEntry.length < targetLen) {
                                confirmEntry += digit
                                if (confirmEntry.length == targetLen) submitNumeric()
                            }
                        }
                    },
                    onBackspace = {
                        if (!confirming && firstEntry.isNotEmpty()) firstEntry = firstEntry.dropLast(1)
                        else if (confirming && confirmEntry.isNotEmpty()) confirmEntry = confirmEntry.dropLast(1)
                    },
                    onSubmit = ::submitNumeric
                )
            } else {
                Button(
                    onClick = { submitNumeric() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (confirming) "Seal Vault & Continue" else "Next")
                }
            }

            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onSkip, modifier = Modifier.testTag("skip_lock_button")) {
                Text("Set up later in Security Center", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
