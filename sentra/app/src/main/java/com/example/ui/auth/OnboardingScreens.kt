package com.example.ui.auth

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.TrustedContact
import com.example.data.model.UserProfile
import com.example.ui.components.SentraGlassCard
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

@Composable
fun SentraSplashScreen(
    onFinished: () -> Unit
) {
    val pulse by rememberInfiniteTransition(label = "splash_pulse").animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1350L)
        onFinished()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(SentraBgPrimary, SentraBgSecondary, SentraBgPrimary))
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(164.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(SentraElectricBlue.copy(alpha = 0.25f), Color.Transparent)
                        )
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_onboarding_guardian),
                    contentDescription = "SENTRA Guardian Shield",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(136.dp)
                        .clip(CircleShape)
                )
            }
            Spacer(Modifier.height(28.dp))
            Text(
                text = "SENTRA",
                style = MaterialTheme.typography.displayLarge.copy(letterSpacing = 6.sp),
                color = SentraTextPrimary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "YOUR PERSONAL SAFETY GUARDIAN",
                style = MaterialTheme.typography.labelMedium,
                color = SentraBrightCyan
            )
        }
    }
}

private data class CapabilitySlide(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun AuthOnboardingScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val slides = remember {
        listOf(
            CapabilitySlide(
                title = "Instant One-Tap SOS",
                subtitle = "Press and hold to log an incident, capture GPS coordinates, prepare your emergency message, and launch SMS or 112 immediately.",
                icon = Icons.Default.Security,
                accent = SentraEmergencyRed
            ),
            CapabilitySlide(
                title = "Voice-Triggered Guardian",
                subtitle = "Configure a custom safety phrase with an optional foreground microphone service and confirmation safeguard.",
                icon = Icons.Default.Mic,
                accent = SentraBrightCyan
            ),
            CapabilitySlide(
                title = "Nearby Police & SENTRA AI",
                subtitle = "Locate nearby police stations on a live radar view and get calm, real-time safety guidance from Gemini AI.",
                icon = Icons.Default.AutoAwesome,
                accent = SentraElectricBlue
            )
        )
    }
    val pagerState = rememberPagerState(pageCount = { slides.size })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(SentraBgPrimary, SentraBgSecondary, SentraBgPrimary))
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = SentraBrightCyan,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "SENTRA",
                    style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 3.sp),
                    color = SentraTextPrimary
                )
            }
            Text(
                text = "Your Personal Safety Guardian",
                style = MaterialTheme.typography.bodyMedium,
                color = SentraTextSecondary
            )

            Spacer(Modifier.height(20.dp))

            Image(
                painter = painterResource(id = R.drawable.img_onboarding_guardian),
                contentDescription = "SENTRA protective shield illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(22.dp))
            )

            Spacer(Modifier.height(20.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val slide = slides[page]
                SentraGlassCard(accentColor = slide.accent) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = slide.accent.copy(alpha = 0.16f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = slide.icon,
                                    contentDescription = null,
                                    tint = slide.accent
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = slide.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = SentraTextPrimary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = slide.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(slides.size) { index ->
                    val active = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 24.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (active) SentraBrightCyan else SentraBorderSubtle)
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            Button(
                onClick = {
                    isLoading = true
                    errorMessage = null
                    AuthHelper.onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        onAuthCancelled = {
                            isLoading = false
                            errorMessage = "Sign-in was cancelled. Tap below to choose your Google account."
                        }
                    )
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("google_sign_in_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SentraElectricBlue,
                    contentColor = SentraTextPrimary
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = SentraTextPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = "Continue with Google",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = SentraEmergencyRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SentraEmergencyRed.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Your safety profile, trusted contacts, and incident history are securely isolated to your authenticated Google account in Cloud Firestore.",
                style = MaterialTheme.typography.bodyMedium,
                color = SentraTextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun PostAuthOnboardingFlow(
    initialProfile: UserProfile?,
    defaultName: String,
    defaultEmail: String?,
    defaultPhoto: String?,
    contacts: List<TrustedContact>,
    onSaveProfile: (fullName: String, phone: String?, emergencyInfo: String?, lang: String, customMsg: String, photoUri: String?, done: Boolean) -> Unit,
    onAddContact: (TrustedContact) -> Unit,
    onDeleteContact: (String) -> Unit,
    onComplete: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0 = Profile, 1 = Contacts, 2 = Permissions

    BackHandler(enabled = step > 0) {
        step -= 1
    }

    var fullName by remember(initialProfile) {
        mutableStateOf(initialProfile?.fullName?.ifBlank { defaultName } ?: defaultName)
    }
    var phone by remember(initialProfile) { mutableStateOf(initialProfile?.phoneNumber.orEmpty()) }
    var emergencyInfo by remember(initialProfile) { mutableStateOf(initialProfile?.emergencyInfo.orEmpty()) }
    var selectedLang by remember(initialProfile) {
        mutableStateOf(initialProfile?.preferredLanguage ?: "en-IN")
    }
    var customMessage by remember(initialProfile) {
        mutableStateOf(initialProfile?.customEmergencyMessage ?: UserProfile.DEFAULT_SOS_TEMPLATE)
    }
    var photoUri by remember(initialProfile) {
        mutableStateOf(initialProfile?.photoUri ?: defaultPhoto)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) photoUri = uri.toString()
    }

    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var contactRelation by remember { mutableStateOf("Family") }
    var contactEmail by remember { mutableStateOf("") }
    var contactError by remember { mutableStateOf<String?>(null) }

    var locationGranted by remember { mutableStateOf(false) }
    var micGranted by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        locationGranted = result.values.any { it }
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SentraBgPrimary, SentraBgSecondary)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = when (step) {
                0 -> "Step 1 of 3 • Safety Profile"
                1 -> "Step 2 of 3 • Trusted Contacts"
                else -> "Step 3 of 3 • Safety Permissions"
            },
            style = MaterialTheme.typography.labelMedium,
            color = SentraBrightCyan
        )
        LinearProgressIndicator(
            progress = { (step + 1) / 3f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = SentraBrightCyan,
            trackColor = SentraCardBg
        )

        when (step) {
            0 -> {
                Text(
                    text = "Set up your Guardian Profile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SentraTextPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(SentraCardBg)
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
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Choose Photo")
                    }
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input")
                )
                if (!defaultEmail.isNullOrBlank()) {
                    Text(
                        text = "Signed in as $defaultEmail",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraTextSecondary
                    )
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Your Phone Number (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emergencyInfo,
                    onValueChange = { emergencyInfo = it },
                    label = { Text("Medical / Emergency Notes (Optional, e.g. Blood Group)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Preferred Language", style = MaterialTheme.typography.labelLarge, color = SentraTextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("en-IN" to "English", "hi-IN" to "Hindi", "en-US" to "English (US)").forEach { (code, label) ->
                        OutlinedButton(
                            onClick = { selectedLang = code },
                            border = BorderStroke(
                                1.dp,
                                if (selectedLang == code) SentraBrightCyan else SentraBorderSubtle
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(label, color = if (selectedLang == code) SentraBrightCyan else SentraTextSecondary)
                        }
                    }
                }
                OutlinedTextField(
                    value = customMessage,
                    onValueChange = { customMessage = it },
                    label = { Text("Emergency SOS Message Template") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onSaveProfile(fullName, phone, emergencyInfo, selectedLang, customMessage, photoUri, false)
                        step = 1
                    },
                    enabled = fullName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_next_contacts"),
                    colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue)
                ) {
                    Text("Save & Continue")
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }

            1 -> {
                Text(
                    text = "Add Trusted Contacts",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SentraTextPrimary
                )
                Text(
                    text = "Add people you trust to receive your emergency SMS alerts. SENTRA never uses fake contacts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SentraTextSecondary
                )

                SentraGlassCard(accentColor = SentraElectricBlue) {
                    OutlinedTextField(
                        value = contactName,
                        onValueChange = { contactName = it; contactError = null },
                        label = { Text("Contact Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_contact_name")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = contactPhone,
                        onValueChange = { contactPhone = it; contactError = null },
                        label = { Text("Phone Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_contact_phone")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = contactRelation,
                            onValueChange = { contactRelation = it },
                            label = { Text("Relationship") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = contactEmail,
                            onValueChange = { contactEmail = it },
                            label = { Text("Email (Opt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!contactError.isNullOrBlank()) {
                        Text(
                            text = contactError.orEmpty(),
                            color = SentraEmergencyRed,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (contactName.isBlank() || contactPhone.trim().length < 3) {
                                contactError = "Enter a valid name and phone number."
                            } else {
                                onAddContact(
                                    TrustedContact(
                                        name = contactName.trim(),
                                        phoneNumber = contactPhone.trim(),
                                        relationship = contactRelation.trim().ifBlank { "Family" },
                                        email = contactEmail.trim().ifBlank { null }
                                    )
                                )
                                contactName = ""
                                contactPhone = ""
                                contactEmail = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("onboarding_add_contact_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add Trusted Contact")
                    }
                }

                contacts.forEach { contact ->
                    SentraGlassCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                                Text(
                                    "${contact.relationship} • ${contact.phoneNumber}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SentraTextSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteContact(contact.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove contact", tint = SentraEmergencyRed)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { step = 0 },
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = { step = 2 },
                        modifier = Modifier.weight(1f).height(50.dp).testTag("onboarding_next_permissions"),
                        colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue)
                    ) {
                        Text(if (contacts.isEmpty()) "Skip for Now" else "Next")
                    }
                }
            }

            else -> {
                Text(
                    text = "Permissions & Safeguards",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SentraTextPrimary
                )
                Text(
                    text = "SENTRA only accesses location and microphone when you grant permission and use safety features.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SentraTextSecondary
                )

                PermissionExplainCard(
                    title = "Location Access",
                    description = "Captures your GPS coordinates during SOS alerts and discovers nearby police stations.",
                    icon = Icons.Default.LocationOn,
                    granted = locationGranted,
                    onRequest = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )
                PermissionExplainCard(
                    title = "Microphone Access",
                    description = "Enables your custom Voice SOS phrase and spoken input in SENTRA AI.",
                    icon = Icons.Default.Mic,
                    granted = micGranted,
                    onRequest = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionExplainCard(
                        title = "Notifications",
                        description = "Shows SOS status updates, Voice Guard foreground indicator, and Check-In alerts.",
                        icon = Icons.Default.NotificationsActive,
                        granted = notifGranted,
                        onRequest = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { step = 1 },
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = onComplete,
                        modifier = Modifier.weight(1f).height(52.dp).testTag("onboarding_finish_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = SentraSuccessGreen)
                    ) {
                        Text("Enter SENTRA", color = SentraBgPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionExplainCard(
    title: String,
    description: String,
    icon: ImageVector,
    granted: Boolean,
    onRequest: () -> Unit
) {
    SentraGlassCard(accentColor = if (granted) SentraSuccessGreen else SentraElectricBlue) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) SentraSuccessGreen else SentraBrightCyan,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = SentraTextPrimary)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = SentraTextSecondary)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SentraSuccessGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Permission Granted", style = MaterialTheme.typography.labelLarge, color = SentraSuccessGreen)
            }
        } else {
            OutlinedButton(
                onClick = onRequest,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Allow $title")
            }
        }
    }
}
