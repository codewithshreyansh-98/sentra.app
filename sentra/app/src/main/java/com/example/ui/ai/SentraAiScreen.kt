package com.example.ui.ai

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.AiChatMessage
import com.example.sos.SosEngine
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.dashboard.AiStreamState
import com.example.ui.theme.SentraBgPrimary
import com.example.ui.theme.SentraBgSecondary
import com.example.ui.theme.SentraBorderSubtle
import com.example.ui.theme.SentraBrightCyan
import com.example.ui.theme.SentraCardBg
import com.example.ui.theme.SentraCardBgElevated
import com.example.ui.theme.SentraElectricBlue
import com.example.ui.theme.SentraEmergencyRed
import com.example.ui.theme.SentraTextPrimary
import com.example.ui.theme.SentraTextSecondary

@Composable
fun SentraAiScreen(
    messages: List<AiChatMessage>,
    streamState: AiStreamState,
    spokenResponsesEnabled: Boolean,
    isOnline: Boolean,
    sosEngine: SosEngine,
    onSendMessage: (String) -> Unit,
    onVoiceInput: ((String) -> Unit) -> Unit,
    onToggleSpokenResponses: (Boolean) -> Unit,
    onQuickSos: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onVoiceInput { transcript ->
                inputText = transcript
            }
        } else {
            onShowMessage("Microphone permission is needed for voice input.")
        }
    }

    val quickPrompts = remember {
        listOf(
            "What should I do if I feel unsafe?",
            "Find the nearest police station",
            "Help me share my location",
            "How do I contact emergency services?",
            "Explain how my SOS system works"
        )
    }

    LaunchedEffect(messages.size, streamState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SentraBgPrimary, SentraBgSecondary, SentraBgPrimary)))
    ) {
        // Emergency Safety Bar (AI never blocks manual SOS or 112)
        Surface(
            color = SentraCardBg,
            border = BorderStroke(1.dp, SentraBorderSubtle)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SentraBrightCyan)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("SENTRA AI", style = MaterialTheme.typography.titleLarge, color = SentraTextPrimary)
                            Text("Gemini Safety Companion", style = MaterialTheme.typography.labelSmall, color = SentraBrightCyan)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = { onToggleSpokenResponses(!spokenResponsesEnabled) }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Toggle spoken replies",
                                tint = if (spokenResponsesEnabled) SentraBrightCyan else SentraTextSecondary
                            )
                        }
                        Button(
                            onClick = {
                                if (!sosEngine.dialEmergency112(context)) {
                                    onShowMessage("Dial 112 manually if dialer is unavailable.")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SentraEmergencyRed),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("112", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onQuickSos,
                            colors = ButtonDefaults.buttonColors(containerColor = SentraElectricBlue),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SOS", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (!isOnline) {
                    Spacer(Modifier.height(8.dp))
                    OfflineStatusBanner(isOnline = false)
                }
            }
        }

        // Chat Feed
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubble(isUser = msg.isUser, text = msg.text, isError = msg.isError)
            }

            when (streamState) {
                is AiStreamState.Loading -> {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = SentraBrightCyan,
                                strokeWidth = 2.dp
                            )
                            Text("SENTRA AI is thinking...", style = MaterialTheme.typography.bodyMedium, color = SentraTextSecondary)
                        }
                    }
                }

                is AiStreamState.Streaming -> {
                    item {
                        ChatBubble(isUser = false, text = streamState.partialText, isError = false)
                    }
                }

                else -> Unit
            }
        }

        // Quick Suggestion Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(quickPrompts) { prompt ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SentraCardBgElevated,
                    border = BorderStroke(1.dp, SentraElectricBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.clickable { onSendMessage(prompt) }
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SentraBrightCyan,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Input Composer
        Surface(
            color = SentraBgSecondary,
            border = BorderStroke(1.dp, SentraBorderSubtle)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                IconButton(
                    onClick = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            onVoiceInput { transcript -> inputText = transcript }
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("ai_voice_input_button")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Speak to SENTRA AI", tint = SentraBrightCyan)
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask SENTRA AI for safety guidance...") },
                    maxLines = 3,
                    modifier = Modifier.weight(1f).testTag("ai_chat_input")
                )

                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        val query = inputText
                        inputText = ""
                        onSendMessage(query)
                    },
                    enabled = inputText.isNotBlank() && streamState !is AiStreamState.Loading && streamState !is AiStreamState.Streaming,
                    modifier = Modifier.size(48.dp).testTag("ai_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = if (inputText.isNotBlank()) SentraBrightCyan else SentraTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    isUser: Boolean,
    text: String,
    isError: Boolean
) {
    Box(
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = when {
                isError -> SentraEmergencyRed.copy(alpha = 0.16f)
                isUser -> SentraElectricBlue
                else -> SentraCardBg
            },
            border = BorderStroke(
                1.dp,
                when {
                    isError -> SentraEmergencyRed.copy(alpha = 0.5f)
                    isUser -> SentraElectricBlue
                    else -> SentraBorderSubtle
                }
            ),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = SentraTextPrimary,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}
