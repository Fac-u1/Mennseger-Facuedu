package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.auth.LocalAccountManager
import com.example.auth.PhoneNumberFormatter
import com.example.i18n.AppLanguage
import com.example.i18n.AppLanguageManager
import com.example.i18n.AppStrings
import com.example.notifications.MessageNotificationManager
import com.example.study.SantaElenaCampus
import com.example.ui.components.E2eeKeyShareCard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SecurityProfileScreen(
    uid: String,
    displayName: String,
    email: String?,
    photoUrl: String?,
    publicKeyFingerprint: String,
    publicKeyBase64: String,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    isGuestMode: Boolean = false,
    onOpenAdsSettings: (() -> Unit)? = null,
    phoneNumber: String = PhoneNumberFormatter.deriveShortNumber(uid),
    accountKind: String = LocalAccountManager.ACCOUNT_KIND_STANDARD,
    campusId: String? = null,
    strings: AppStrings = AppStrings.ES,
    onSelectLanguage: ((AppLanguage) -> Unit)? = null,
    onSwitchStudyCampus: ((SantaElenaCampus) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val isStudyMode = accountKind == LocalAccountManager.ACCOUNT_KIND_SANTA_ELENA_STUDY
    val activeCampus = SantaElenaCampus.fromWireId(campusId)

    val notificationsEnabled by remember(uid, isGuestMode) {
        MessageNotificationManager.observeEnabled(context, uid, isGuestMode)
    }.collectAsStateWithLifecycle()
    var notificationStatusHint by remember { mutableStateOf<String?>(null) }
    var pendingTestAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            MessageNotificationManager.setEnabled(context, uid, isGuestMode, true)
            MessageNotificationManager.ensureChannel(context)
            notificationStatusHint = if (pendingTestAfterPermission) {
                val sent = MessageNotificationManager.notifyNewMessage(
                    context = context,
                    uid = uid,
                    isGuestMode = isGuestMode,
                    senderName = displayName,
                    messagePreview = if (strings.language == AppLanguage.EN) {
                        "Test push notification enabled."
                    } else {
                        "Notificación push de prueba activada."
                    },
                    chatId = "test_preview"
                )
                pendingTestAfterPermission = false
                if (sent) {
                    if (strings.language == AppLanguage.EN) "Test notification sent." else "Notificación de prueba enviada."
                } else {
                    if (strings.language == AppLanguage.EN) "Push notifications enabled." else "Notificaciones push habilitadas."
                }
            } else {
                if (strings.language == AppLanguage.EN) "Push notifications enabled." else "Notificaciones push habilitadas."
            }
        } else {
            pendingTestAfterPermission = false
            MessageNotificationManager.setEnabled(context, uid, isGuestMode, false)
            notificationStatusHint = if (strings.language == AppLanguage.EN) {
                "Android permission denied. Enable it in System Settings."
            } else {
                "Permiso denegado en Android. Habilitalo desde Ajustes del sistema."
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle, style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = displayName,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = displayName.take(2).uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = phoneNumber,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!email.isNullOrBlank()) {
                            Text(
                                email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = when {
                                isGuestMode -> strings.guestAccountBadge
                                isStudyMode -> strings.studyAccountBadge
                                else -> strings.standardAccountBadge
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isGuestMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Santa Elena Campus Card when in Study Version
            if (isStudyMode) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("santa_elena_campus_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.santaElenaCampusTitle, style = MaterialTheme.typography.titleSmall)
                        }
                        if (activeCampus != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = activeCampus.label(strings.language),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = activeCampus.address(strings.language),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (onSwitchStudyCampus != null) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = activeCampus == SantaElenaCampus.MONTEVIDEO_MALVIN,
                                    onClick = { onSwitchStudyCampus(SantaElenaCampus.MONTEVIDEO_MALVIN) },
                                    label = { Text(SantaElenaCampus.MONTEVIDEO_MALVIN.shortLabel(strings.language)) },
                                    modifier = Modifier.testTag("switch_campus_montevideo")
                                )
                                FilterChip(
                                    selected = activeCampus == SantaElenaCampus.LAGOMAR,
                                    onClick = { onSwitchStudyCampus(SantaElenaCampus.LAGOMAR) },
                                    label = { Text(SantaElenaCampus.LAGOMAR.shortLabel(strings.language)) },
                                    modifier = Modifier.testTag("switch_campus_lagomar")
                                )
                            }
                        }
                    }
                }
            }

            // Short Phone Number & ECDH Fingerprint Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(strings.shortNumberTitle, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = strings.shortNumberSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = phoneNumber,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("short_phone_number_text")
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(phoneNumber))
                                    Toast.makeText(context, "${strings.numberCopiedToast}: $phoneNumber", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("copy_phone_number_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = strings.numberCopiedToast)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(strings.fingerprintTitle, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = publicKeyFingerprint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${strings.publicKeyPrefix} ${publicKeyBase64.take(42)}...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // App Language Switcher Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(strings.languageCardTitle, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = strings.languageCardSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = strings.language == AppLanguage.ES,
                            onClick = {
                                if (onSelectLanguage != null) {
                                    onSelectLanguage(AppLanguage.ES)
                                } else {
                                    AppLanguageManager.selectLanguage(context, AppLanguage.ES)
                                }
                            },
                            label = { Text("Español") },
                            modifier = Modifier.testTag("settings_lang_es")
                        )
                        FilterChip(
                            selected = strings.language == AppLanguage.EN,
                            onClick = {
                                if (onSelectLanguage != null) {
                                    onSelectLanguage(AppLanguage.EN)
                                } else {
                                    AppLanguageManager.selectLanguage(context, AppLanguage.EN)
                                }
                            },
                            label = { Text("English") },
                            modifier = Modifier.testTag("settings_lang_en")
                        )
                    }
                }
            }

            E2eeKeyShareCard(
                uid = uid,
                displayName = displayName,
                publicKeyFingerprint = publicKeyFingerprint,
                publicKeyBase64 = publicKeyBase64,
                phoneNumber = phoneNumber,
                strings = strings
            )

            if (onOpenAdsSettings != null) {
                Card(
                    onClick = onOpenAdsSettings,
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_ads_settings_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Column {
                                Text(
                                    text = strings.adsCardTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = strings.adsCardSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = strings.adsCardTitle,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (notificationsEnabled) {
                                    Icons.Filled.NotificationsActive
                                } else {
                                    Icons.Filled.NotificationsOff
                                },
                                contentDescription = null,
                                tint = if (notificationsEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Column {
                                Text(
                                    text = strings.pushTitle,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (notificationsEnabled) strings.pushEnabledDesc else strings.pushDisabledDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (!wantEnabled) {
                                    MessageNotificationManager.setEnabled(context, uid, isGuestMode, false)
                                    notificationStatusHint = strings.pushDisabledDesc
                                } else if (
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !MessageNotificationManager.hasSystemPermission(context)
                                ) {
                                    pendingTestAfterPermission = false
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    MessageNotificationManager.setEnabled(context, uid, isGuestMode, true)
                                    MessageNotificationManager.ensureChannel(context)
                                    notificationStatusHint = strings.pushEnabledDesc
                                }
                            },
                            modifier = Modifier.testTag("push_notifications_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !MessageNotificationManager.hasSystemPermission(context)
                            ) {
                                pendingTestAfterPermission = true
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val sent = MessageNotificationManager.notifyNewMessage(
                                    context = context,
                                    uid = uid,
                                    isGuestMode = isGuestMode,
                                    senderName = displayName,
                                    messagePreview = if (strings.language == AppLanguage.EN) {
                                        "New E2EE encrypted message (test)."
                                    } else {
                                        "Nuevo mensaje cifrado E2EE (prueba)."
                                    },
                                    chatId = "test_preview"
                                )
                                notificationStatusHint = if (sent) {
                                    if (strings.language == AppLanguage.EN) "Push notification sent." else "Notificación push enviada."
                                } else {
                                    strings.pushDisabledDesc
                                }
                            }
                        },
                        enabled = notificationsEnabled,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_push_notification_button")
                    ) {
                        Text(strings.pushTestButton)
                    }

                    val hint = notificationStatusHint
                    if (!hint.isNullOrBlank()) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.DarkMode, contentDescription = null)
                        Column {
                            Text(strings.darkThemeTitle, style = MaterialTheme.typography.titleSmall)
                            Text(strings.darkThemeSubtitle, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = onToggleTheme,
                        modifier = Modifier.testTag("theme_toggle_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.error
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isGuestMode) strings.deleteGuestAndExit else strings.signOut)
            }
        }
    }
}
