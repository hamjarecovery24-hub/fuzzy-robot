package com.hamja.applocker.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hamja.applocker.data.InstalledApp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainDashboardScreen(
    uiState: MainUiState,
    biometricsAvailable: Boolean,
    onSearchQueryChanged: (String) -> Unit,
    onToggleShowLockedOnly: () -> Unit,
    onToggleAppLocked: (String, Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRefreshApps: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onRequestChangePin: () -> Unit,
    loadIcon: suspend (String, Int) -> ImageBitmap?
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Hamja App Locker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${uiState.lockedPackages.size} protected",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onRequestChangePin) {
                        Text("Change PIN")
                    }
                    IconButton(onClick = onRefreshApps) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh installed apps"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AccessibilityStatusCard(
                isEnabled = uiState.isAccessibilityEnabled,
                onOpenSettings = onOpenAccessibilitySettings,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (biometricsAvailable) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Unlock with Biometrics",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Use fingerprint or face unlock alongside PIN",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.isBiometricEnabled,
                        onCheckedChange = onToggleBiometric
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Search apps") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    }
                )
                FilterChip(
                    selected = uiState.showLockedOnly,
                    onClick = onToggleShowLockedOnly,
                    label = { Text("Locked") }
                )
            }

            HorizontalDivider()

            when {
                uiState.isLoadingApps -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                uiState.apps.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching apps found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(
                            items = uiState.apps,
                            key = { it.packageName }
                        ) { app ->
                            val isLocked = app.packageName in uiState.lockedPackages
                            InstalledAppRow(
                                app = app,
                                isLocked = isLocked,
                                onCheckedChange = { checked ->
                                    onToggleAppLocked(app.packageName, checked)
                                },
                                loadIcon = loadIcon
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessibilityStatusCard(
    isEnabled: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isEnabled) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
    }
    val contentColor = if (isEnabled) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.error
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isEnabled) Icons.Default.Check else Icons.Default.Warning,
                contentDescription = null,
                tint = contentColor
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isEnabled) {
                        "App Lock Service Active"
                    } else {
                        "Accessibility Service Required"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
                Text(
                    text = if (isEnabled) {
                        "Protected apps prompt for authentication when opened."
                    } else {
                        "Enable Hamja App Locker Monitor in Accessibility Settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isEnabled) {
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = onOpenAccessibilitySettings) {
                    Text("Enable")
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(onClick = onOpenAccessibilitySettings) {
                    Text("Settings")
                }
            }
        }
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledApp,
    isLocked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    loadIcon: suspend (String, Int) -> ImageBitmap?
) {
    val iconSizeDp = 40.dp
    val iconSizePx = with(LocalDensity.current) { iconSizeDp.roundToPx() }
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = app.packageName) {
        value = loadIcon(app.packageName, iconSizePx)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap!!,
                contentDescription = app.label,
                modifier = Modifier
                    .size(iconSizeDp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(iconSizeDp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Switch(
            checked = isLocked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun PinSetupFlowScreen(
    isChangingPin: Boolean,
    onCancel: (() -> Unit)?,
    onPinCreated: (String) -> Unit
) {
    var step by remember { mutableStateOf(0) }
    var firstPin by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PinPadView(
                title = when {
                    step == 0 && isChangingPin -> "Enter New PIN"
                    step == 0 -> "Create Master PIN"
                    else -> "Confirm Your PIN"
                },
                subtitle = if (step == 0) {
                    "Choose a 4 to 6 digit PIN to protect your locked apps"
                } else {
                    "Re-enter the same PIN to confirm"
                },
                pinLength = currentPin.length,
                errorMessage = errorMessage,
                showBiometricButton = false,
                submitLabel = if (step == 0) "Next" else "Save PIN",
                onDigitClick = { digit ->
                    if (currentPin.length < 6) {
                        currentPin += digit
                        errorMessage = null
                    }
                },
                onBackspaceClick = {
                    if (currentPin.isNotEmpty()) {
                        currentPin = currentPin.dropLast(1)
                        errorMessage = null
                    }
                },
                onSubmitClick = {
                    if (currentPin.length < 4) {
                        errorMessage = "Enter at least 4 digits"
                        return@PinPadView
                    }
                    if (step == 0) {
                        firstPin = currentPin
                        currentPin = ""
                        step = 1
                    } else {
                        if (currentPin == firstPin) {
                            onPinCreated(currentPin)
                        } else {
                            errorMessage = "PINs did not match. Try again."
                            currentPin = ""
                            firstPin = ""
                            step = 0
                        }
                    }
                },
                onBiometricClick = {}
            )

            if (onCancel != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
fun AppUnlockScreen(
    title: String,
    subtitle: String,
    showBiometricButton: Boolean,
    autoTriggerBiometrics: Boolean,
    onVerifyPin: (String) -> Boolean,
    onTriggerBiometrics: () -> Unit,
    onUnlocked: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(autoTriggerBiometrics, showBiometricButton) {
        if (autoTriggerBiometrics && showBiometricButton) {
            onTriggerBiometrics()
        }
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            PinPadView(
                title = title,
                subtitle = subtitle,
                pinLength = enteredPin.length,
                errorMessage = errorMessage,
                showBiometricButton = showBiometricButton,
                submitLabel = "Unlock",
                onDigitClick = { digit ->
                    if (enteredPin.length < 6) {
                        enteredPin += digit
                        errorMessage = null
                    }
                },
                onBackspaceClick = {
                    if (enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                        errorMessage = null
                    }
                },
                onSubmitClick = {
                    if (onVerifyPin(enteredPin)) {
                        enteredPin = ""
                        errorMessage = null
                        onUnlocked()
                    } else {
                        enteredPin = ""
                        errorMessage = "Incorrect PIN. Try again."
                    }
                },
                onBiometricClick = onTriggerBiometrics
            )
        }
    }
}
