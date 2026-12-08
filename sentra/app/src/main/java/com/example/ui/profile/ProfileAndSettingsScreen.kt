package com.example.ui.profile

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.local.LocalSafetyPrefs
import com.example.data.model.TrustedContact
import com.example.data.model.UserProfile
import com.example.ui.components.SentraGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SentraBgPrimary
import com.example.ui.theme.SentraBgSecondary
import com.example.ui.theme.SentraBorderSubtle
import com.example.ui.theme.SentraBrightCyan
import com.example.ui.theme.SentraCardBg
import com.example.ui.theme.SentraElectricBlue
import com.example.ui.theme.SentraEmergencyRed
import com.example.ui.theme.SentraSuccessGreen
import com.example.ui.theme.SentraTextPrimary
import com.example.ui.theme.SentraTextSecondary
import com.example.voice.VoiceGuardStatus

@Composable
fun ProfileAndSettingsScreen(
    profile: UserProfile?,
    contacts: List<TrustedContact>,
    localPrefs: LocalSafetyPrefs,
    voiceGuardStatus: VoiceGuardStatus,
    onSaveProfile: (fullName: String, phone: String?, emergencyInfo: String?, lang: String, customMsg: String, photoUri: String?, done: Boolean) -> Unit,
    onUpdateSafetySettings: (voiceEnabled: Boolean, phrase: String, lang: String, customMsg: String, checkInMins: Long, aiSpoken: Boolean, locShare: Boolean) -> Unit,
    onToggleVoiceGuard: (enable: Boolean, phrase: String, lang: String) -> Unit,
    onTestVoicePhrase: ((transcript: String, matched: Boolean) -> Unit) -> Unit,
    onSaveContact: (TrustedContact) -> Unit,
    onDeleteContact: (String) -> Unit,
    onMoveContact: (List<TrustedContact>, Int, Boolean) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccountAndData: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    var fullName by remember(profile) { mutableStateOf(profile?.fullName.orEmpty()) }
    var phone by remember(profile) { mutableStateOf(profile?.phoneNumber.orEmpty()) }
    var emergencyInfo by remember(profile) { mutableStateOf(profile?.emergencyInfo.orEmpty()) }
    var photoUri by remember(profile) { mutableStateOf(profile?.photoUri) }
    var preferredLang by remember(profile, localPrefs) {
        mutableStateOf(profile?.preferredLanguage ?: localPrefs.preferredLanguage)
    }
    var customMessage by remember(profile, localPrefs) {
        mutableStateOf(profile?.customEmergencyMessage ?: localPrefs.customEmergencyMessage)
    }
    var voicePhrase by remember(profile, localPrefs) {
        mutableStateOf(profile?.voicePhrase ?: localPrefs.voicePhrase)
    }
    var checkInMins by remember(profile, localPrefs) {
        mutableStateOf(profile?.checkInReminderMinutes ?: localPrefs.checkInReminderMinutes)
    }
    var aiSpoken by remember(profile, localPrefs) {
        mutableStateOf(profile?.aiSpokenResponsesEnabled ?: localPrefs.aiSpokenResponses)
    }
    var locationSharing by remember(profile, localPrefs) {
        mutableStateOf(profile?.locationSharingEnabled ?: localPrefs.locationSharingEnabled)
    }

    var testResultText by remember { mutableStateOf<String?>(null) }
    var editingContact by remember { mutableStateOf<TrustedContact?>(null) }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoUri = uri.toString()
            onSaveProfile(fullName, phone, emergencyInfo, preferredLang, customMessage, photoUri, true)
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleVoiceGuard(true, voicePhrase, preferredLang)
        } else {
            onShowMessage("Microphone permission denied.")
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SentraBgPrimary, SentraBgSecondary, SentraBgPrimary)))
    ) {
        item {
            Text(
                text = "Profile & Safety Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = SentraTextPrimary
            )
        }

        // User Profile Card
        item {
            SentraGlassCard(accentColor = SentraElectricBlue) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(SentraBgPrimary)
                    ) {
                        if (!photoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = photoUri,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = SentraBrightCyan)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(fullName.ifBlank { "Sentra Guardian" }, style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                        profile?.email?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = SentraTextSecondary)
                        }
                    }
                    IconButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = "Change photo", tint = SentraBrightCyan)
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = emergencyInfo,
                    onValueChange = { emergencyInfo = it },
                    label = { Text("Medical / Emergency Info (Blood group, allergies)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onSaveProfile(fullName, phone, emergencyInfo, preferredLang, customMessage, photoUri, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_profile_button")
                ) {
                    Text("Save Profile")
                }
            }
        }

        // Trusted Contacts Section
        item {
            SentraGlassCard(accentColor = SentraBrightCyan) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Trusted Contacts (${contacts.size})", style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                    Button(
                        onClick = { showAddContactDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                        modifier = Modifier.height(48.dp).testTag("add_trusted_contact_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (contacts.isEmpty()) {
                    Text(
                        text = "No trusted contacts added yet. Add family or friends to prefill emergency SMS alerts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        contacts.forEachIndexed { idx, contact ->
                            androidx.compose.material3.Surface(
                                shape = MaterialTheme.shapes.small,
                                color = SentraBgPrimary,
                                border = BorderStroke(1.dp, SentraBorderSubtle)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${idx + 1} ${contact.name}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SentraTextPrimary
                                        )
                                        Text(
                                            text = "${contact.relationship} • ${contact.phoneNumber}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SentraTextSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveContact(contacts, idx, true) },
                                        enabled = idx > 0
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", tint = SentraBrightCyan)
                                    }
                                    IconButton(
                                        onClick = { onMoveContact(contacts, idx, false) },
                                        enabled = idx < contacts.lastIndex
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", tint = SentraBrightCyan)
                                    }
                                    IconButton(onClick = { editingContact = contact }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit contact", tint = SentraTextPrimary)
                                    }
                                    IconButton(onClick = { onDeleteContact(contact.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete contact", tint = SentraEmergencyRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Voice-Activated SOS Config
        item {
            SentraGlassCard(accentColor = SentraBrightCyan) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = SentraBrightCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Voice-Activated SOS", style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                    }
                    StatusPill(
                        text = if (voiceGuardStatus.isServiceActive) "ACTIVE" else "INACTIVE",
                        color = if (voiceGuardStatus.isServiceActive) SentraSuccessGreen else SentraTextSecondary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Uses a user-enabled foreground microphone service with a persistent notification. Triggers a 5-second confirmation prompt when your phrase is heard.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SentraTextSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = voicePhrase,
                    onValueChange = { voicePhrase = it },
                    label = { Text("Emergency Trigger Phrase") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("voice_phrase_input")
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Foreground Voice Listening", style = MaterialTheme.typography.bodyLarge, color = SentraTextPrimary)
                    Switch(
                        checked = voiceGuardStatus.isServiceActive,
                        onCheckedChange = { enable ->
                            if (enable) {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    onToggleVoiceGuard(true, voicePhrase, preferredLang)
                                } else {
                                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            } else {
                                onToggleVoiceGuard(false, voicePhrase, preferredLang)
                            }
                        },
                        modifier = Modifier.testTag("voice_service_switch")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasMic) {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                onTestVoicePhrase { transcript, matched ->
                                    testResultText = if (matched) {
                                        "Matched phrase! Heard: \"$transcript\""
                                    } else {
                                        "Heard: \"$transcript\" (did not match \"$voicePhrase\")"
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("test_voice_phrase_button")
                    ) {
                        Text("Test Phrase")
                    }
                    Button(
                        onClick = {
                            onUpdateSafetySettings(
                                voiceGuardStatus.isServiceActive,
                                voicePhrase,
                                preferredLang,
                                customMessage,
                                checkInMins,
                                aiSpoken,
                                locationSharing
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Save Phrase")
                    }
                }
                testResultText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraBrightCyan,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                voiceGuardStatus.errorMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraEmergencyRed,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }

        // SOS Message, Language & Privacy Controls
        item {
            SentraGlassCard(accentColor = SentraElectricBlue) {
                Text("Safety Preferences & Privacy", style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = customMessage,
                    onValueChange = { customMessage = it },
                    label = { Text("Emergency SOS Message") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text("Language", style = MaterialTheme.typography.labelLarge, color = SentraTextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    listOf("en-IN" to "English", "hi-IN" to "Hindi", "en-US" to "US Eng").forEach { (code, label) ->
                        OutlinedButton(
                            onClick = { preferredLang = code },
                            border = BorderStroke(1.dp, if (preferredLang == code) SentraBrightCyan else SentraBorderSubtle),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text(label, color = if (preferredLang == code) SentraBrightCyan else SentraTextSecondary)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Include GPS Location in SOS", style = MaterialTheme.typography.bodyLarge, color = SentraTextPrimary)
                    Switch(checked = locationSharing, onCheckedChange = { locationSharing = it })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("SENTRA AI Spoken Replies (TTS)", style = MaterialTheme.typography.bodyLarge, color = SentraTextPrimary)
                    Switch(checked = aiSpoken, onCheckedChange = { aiSpoken = it })
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdateSafetySettings(
                            voiceGuardStatus.isServiceActive,
                            voicePhrase,
                            preferredLang,
                            customMessage,
                            checkInMins,
                            aiSpoken,
                            locationSharing
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save Safety Settings")
                }
            }
        }

        // Account Actions
        item {
            SentraGlassCard(accentColor = SentraEmergencyRed) {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showDeleteAccountDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = SentraEmergencyRed),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("delete_account_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete Account & Personal Data")
                }
            }
        }
    }

    if (showAddContactDialog || editingContact != null) {
        val base = editingContact
        var name by remember(base) { mutableStateOf(base?.name.orEmpty()) }
        var cPhone by remember(base) { mutableStateOf(base?.phoneNumber.orEmpty()) }
        var relation by remember(base) { mutableStateOf(base?.relationship ?: "Family") }
        var cEmail by remember(base) { mutableStateOf(base?.email.orEmpty()) }
        var formError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddContactDialog = false; editingContact = null },
            title = { Text(if (base == null) "Add Trusted Contact" else "Edit Trusted Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; formError = null },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cPhone,
                        onValueChange = { cPhone = it; formError = null },
                        label = { Text("Phone Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = relation,
                        onValueChange = { relation = it },
                        label = { Text("Relationship") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cEmail,
                        onValueChange = { cEmail = it },
                        label = { Text("Email (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    formError?.let {
                        Text(it, color = SentraEmergencyRed, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isBlank() || cPhone.trim().length < 3) {
                            formError = "Enter a valid name and phone number."
                        } else {
                            onSaveContact(
                                (base ?: TrustedContact()).copy(
                                    name = name.trim(),
                                    phoneNumber = cPhone.trim(),
                                    relationship = relation.trim().ifBlank { "Family" },
                                    email = cEmail.trim().ifBlank { null }
                                )
                            )
                            showAddContactDialog = false
                            editingContact = null
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddContactDialog = false; editingContact = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Delete Account & Data?") },
            text = {
                Text("This permanently removes your SENTRA profile, trusted contacts, safety check-ins, and emergency history from Firestore and local storage, then signs you out.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccountAndData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SentraEmergencyRed)
                ) {
                    Text("Delete Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel") }
            }
        )
    }
}
