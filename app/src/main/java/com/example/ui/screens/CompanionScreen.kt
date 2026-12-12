package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPasteSearch
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.data.db.ConversationMessageEntity
import com.example.core.data.db.RegisteredModelEntity
import com.example.core.model.AutonomyLevel
import com.example.core.model.FocusTimerState
import com.example.core.model.MessageRole
import com.example.core.model.PersonaPreset
import com.example.core.orchestrator.OrchestratorLiveState
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CalmBluePrimary
import com.example.ui.theme.CalmCalmMintSuccess
import java.util.Locale

@Composable
fun CompanionScreen(
    messages: List<ConversationMessageEntity>,
    liveState: OrchestratorLiveState,
    activeBrain: RegisteredModelEntity?,
    models: List<RegisteredModelEntity>,
    manualBrainOverrideId: String?,
    autoModelRoutingEnabled: Boolean,
    autonomyLevel: AutonomyLevel,
    wakeWordRunning: Boolean,
    offlineLockdown: Boolean,
    personas: List<PersonaPreset>,
    activePersonaId: String,
    pendingSharedText: String?,
    downloadState: com.example.ui.ModelDownloadUiState,
    statusBanner: String?,
    onDismissStatusBanner: () -> Unit,
    onSelectPersona: (PersonaPreset) -> Unit,
    onSelectManualBrainOverride: (String?) -> Unit,
    onToggleFocusTimer: () -> Unit,
    onAnalyzeClipboard: () -> Unit,
    onProcessSharedText: (String) -> Unit,
    onDismissSharedText: () -> Unit,
    onSendMessage: (String) -> Unit,
    onCancelGeneration: () -> Unit,
    onConfirmAction: (Boolean) -> Unit,
    onDismissFallback: () -> Unit,
    onOpenVoice: () -> Unit,
    onLoadModelFromDevice: () -> Unit,
    onOpenBrainsTab: () -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var personaMenuOpen by remember { mutableStateOf(false) }
    var modelMenuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val activePersona = remember(personas, activePersonaId) {
        personas.firstOrNull { it.id == activePersonaId } ?: personas.first()
    }
    val effectiveChipModelName = remember(manualBrainOverrideId, models, activeBrain, autoModelRoutingEnabled) {
        if (manualBrainOverrideId != null) {
            models.firstOrNull { it.id == manualBrainOverrideId }?.displayName ?: "Manual"
        } else if (autoModelRoutingEnabled) {
            "Auto-Route"
        } else {
            activeBrain?.displayName ?: "Built-in"
        }
    }

    LaunchedEffect(messages.size, liveState.streamingReply) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Header bar with active brain, persona switcher, focus timer & voice
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Lily",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clickable(onClick = onOpenBrainsTab)
                                    .testTag("active_brain_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(MintSuccess)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = activeBrain?.displayName ?: "Built-in Hybrid",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (offlineLockdown) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Offline lockdown enabled",
                                    tint = MintSuccess,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                append("${activePersona.name} · ${autonomyLevel.label}")
                                if (wakeWordRunning) append(" · Wake on")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onLoadModelFromDevice,
                            modifier = Modifier.testTag("header_load_model_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "Load model from phone storage",
                                tint = CalmBluePrimary
                            )
                        }
                        IconButton(
                            onClick = onAnalyzeClipboard,
                            modifier = Modifier.testTag("clipboard_analyze_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPasteSearch,
                                contentDescription = "Clean and summarize clipboard"
                            )
                        }
                        if (messages.isNotEmpty()) {
                            IconButton(
                                onClick = onClearChat,
                                modifier = Modifier.testTag("clear_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Clear conversation"
                                )
                            }
                        }
                        FilledIconButton(
                            onClick = onOpenVoice,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = CalmBluePrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Open voice conversation"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        AssistChip(
                            onClick = { personaMenuOpen = true },
                            label = { Text("Persona: ${activePersona.name}", maxLines = 1) },
                            modifier = Modifier.testTag("persona_selector_chip")
                        )
                        DropdownMenu(
                            expanded = personaMenuOpen,
                            onDismissRequest = { personaMenuOpen = false }
                        ) {
                            personas.forEach { preset ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(preset.name, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                preset.tone,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        personaMenuOpen = false
                                        onSelectPersona(preset)
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        AssistChip(
                            onClick = { modelMenuOpen = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Memory,
                                    contentDescription = null,
                                    tint = CalmBluePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(effectiveChipModelName, maxLines = 1) },
                            modifier = Modifier.testTag("quick_model_switcher_chip")
                        )
                        DropdownMenu(
                            expanded = modelMenuOpen,
                            onDismissRequest = { modelMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Auto-Route by Prompt", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "Uses assigned Chat, Reasoning & Coding slots",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    modelMenuOpen = false
                                    onSelectManualBrainOverride(null)
                                }
                            )
                            models.forEach { m ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(m.displayName, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                "${m.format} · ${m.compatibilityStatus}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        modelMenuOpen = false
                                        onSelectManualBrainOverride(m.id)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = SageTealPrimary
                                    )
                                },
                                text = {
                                    Text(
                                        "Load Model from Device...",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SageTealPrimary
                                    )
                                },
                                onClick = {
                                    modelMenuOpen = false
                                    onLoadModelFromDevice()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Manage Brains & Downloads...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    modelMenuOpen = false
                                    onOpenBrainsTab()
                                }
                            )
                        }
                    }

                    FocusTimerChip(
                        focusTimer = liveState.focusTimer,
                        onClick = onToggleFocusTimer
                    )
                }
            }
        }

        // Incoming Android Share-sheet text banner
        AnimatedVisibility(visible = pendingSharedText != null) {
            pendingSharedText?.let { shared ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("shared_text_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Shared to Lily (Firewall-Checked)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = shared.take(180),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onProcessSharedText("Summarize cleanly") }) {
                                Text("Summarize")
                            }
                            OutlinedButton(onClick = { onProcessSharedText("Remember this shared note") }) {
                                Text("Save Note")
                            }
                            TextButton(onClick = onDismissSharedText) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }
        }

        // Automatic fallback notification banner
        AnimatedVisibility(visible = liveState.lastFallbackBanner != null) {
            liveState.lastFallbackBanner?.let { banner ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = AmberSecondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissFallback) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss fallback notice")
                        }
                    }
                }
            }
        }

        // Assisted autonomy confirmation gate
        AnimatedVisibility(visible = liveState.pendingConfirmation != null) {
            liveState.pendingConfirmation?.let { action ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("assisted_confirm_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Confirm Action: ${action.title}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = action.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onConfirmAction(true) },
                                modifier = Modifier.testTag("confirm_action_button")
                            ) {
                                Text("Confirm")
                            }
                            OutlinedButton(
                                onClick = { onConfirmAction(false) },
                                modifier = Modifier.testTag("reject_action_button")
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = downloadState.isDownloading) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = downloadState.statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (downloadState.percent > 0) {
                        LinearProgressIndicator(
                            progress = { downloadState.percent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        AnimatedVisibility(visible = statusBanner != null && !downloadState.isDownloading) {
            statusBanner?.let { banner ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    onClick = onDismissStatusBanner,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$banner (tap to dismiss)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Conversation list or zero-state welcome
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty() && !liveState.isGenerating) {
                ZeroStateCompanionView(
                    onPickPrompt = { prompt -> onSendMessage(prompt) },
                    onOpenVoice = onOpenVoice,
                    onLoadModelFromDevice = onLoadModelFromDevice,
                    onOpenBrains = onOpenBrainsTab,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(messages, key = { it.id }) { msg ->
                        MessageBubble(message = msg)
                    }
                    if (liveState.isGenerating) {
                        item(key = "streaming_bubble") {
                            StreamingBubble(
                                text = liveState.streamingReply.ifEmpty { "Thinking locally..." },
                                onCancel = onCancelGeneration
                            )
                        }
                    }
                }
            }
        }

        // Quick command suggestions strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Open YouTube",
                "15% of 420",
                "12 km to miles",
                "Ask my notes: focus",
                "Remind me in 5 minutes to stretch",
                "Remember that I prefer concise answers",
                "Plan: Organize my daily study routine"
            ).forEach { chipPrompt ->
                AssistChip(
                    onClick = { onSendMessage(chipPrompt) },
                    label = { Text(chipPrompt, maxLines = 1) }
                )
            }
        }

        // Message composer bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask Lily, calculate, or run a command...") },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSendMessage(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                Spacer(modifier = Modifier.width(8.dp))

                if (liveState.isGenerating) {
                    FilledIconButton(
                        onClick = onCancelGeneration,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("stop_generation_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop generation")
                    }
                } else {
                    FilledIconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSendMessage(inputText)
                                inputText = ""
                            } else {
                                onOpenVoice()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = if (inputText.isNotBlank()) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                            contentDescription = if (inputText.isNotBlank()) "Send message" else "Start voice chat"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusTimerChip(
    focusTimer: FocusTimerState,
    onClick: () -> Unit
) {
    val label = if (focusTimer.isActive) {
        val m = focusTimer.remainingSeconds / 60
        val s = focusTimer.remainingSeconds % 60
        String.format(Locale.US, "Focus %02d:%02d", m, s)
    } else {
        "Focus 25m"
    }
    AssistChip(
        onClick = onClick,
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = if (focusTimer.isActive) AmberSecondary else CalmBluePrimary,
                modifier = Modifier.size(16.dp)
            )
        },
        label = { Text(label, maxLines = 1) },
        modifier = Modifier.testTag("focus_timer_chip")
    )
}

@Composable
private fun ZeroStateCompanionView(
    onPickPrompt: (String) -> Unit,
    onOpenVoice: () -> Unit,
    onLoadModelFromDevice: () -> Unit,
    onOpenBrains: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(max = 520.dp)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_lily_avatar_1797059501992),
            contentDescription = "Lily emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(104.dp)
                .clip(CircleShape)
                .border(1.5.dp, CalmBluePrimary.copy(alpha = 0.45f), CircleShape)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Lily · Ready Offline",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Independent, model-agnostic Android companion. Chat naturally offline, launch apps, calculate instantly, or load a local .litertlm brain from your phone's storage.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { onPickPrompt("Open YouTube") },
                modifier = Modifier.testTag("quick_open_youtube_btn")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Try \"Open YouTube\"")
            }
            OutlinedButton(onClick = onOpenVoice) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Voice Chat")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FilledTonalButton(
            onClick = onLoadModelFromDevice,
            modifier = Modifier.testTag("zero_load_model_device_btn")
        ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Load Model from Phone Storage")
        }
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(onClick = onOpenBrains) {
            Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Manage Local Models & GGUF Inspector")
        }
    }
}

@Composable
private fun MessageBubble(message: ConversationMessageEntity) {
    val isUser = message.role == MessageRole.USER.name
    val isSystem = message.role == MessageRole.SYSTEM.name

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                isSystem -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                val urlRegex = remember { Regex("https?://\\S+") }
                val annotatedContent = remember(message.content) {
                    buildAnnotatedString {
                        append(message.content)
                        urlRegex.findAll(message.content).forEach { match ->
                            val cleanUrl = match.value.trimEnd('.', ',', ')', ']')
                            val endIdx = match.range.first + cleanUrl.length
                            addLink(
                                url = LinkAnnotation.Url(
                                    url = cleanUrl,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = SageTealPrimary,
                                            textDecoration = TextDecoration.Underline
                                        )
                                    )
                                ),
                                start = match.range.first,
                                end = endIdx
                            )
                        }
                    }
                }
                Text(
                    text = annotatedContent,
                    style = MaterialTheme.typography.bodyLarge,
                    color = when {
                        isUser -> MaterialTheme.colorScheme.onPrimaryContainer
                        isSystem -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                if (!isUser) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val meta = buildString {
                        append(message.agentRole ?: "ASSISTANT")
                        message.latencyMs?.let { append(" · ${it}ms") }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingBubble(text: String, onCancel: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.widthIn(max = 520.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Streaming locally...",
                    style = MaterialTheme.typography.labelSmall,
                    color = SageTealPrimary
                )
                TextButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CompanionScreenPreview() {
    com.example.ui.theme.LilyTheme(darkTheme = true) {
        CompanionScreen(
            messages = emptyList(),
            liveState = OrchestratorLiveState(),
            activeBrain = null,
            models = emptyList(),
            manualBrainOverrideId = null,
            autoModelRoutingEnabled = true,
            autonomyLevel = AutonomyLevel.AUTHORIZED,
            wakeWordRunning = false,
            offlineLockdown = false,
            personas = PersonaPreset.defaults,
            activePersonaId = PersonaPreset.defaults.first().id,
            pendingSharedText = null,
            downloadState = com.example.ui.ModelDownloadUiState(),
            statusBanner = null,
            onDismissStatusBanner = {},
            onSelectPersona = {},
            onSelectManualBrainOverride = {},
            onToggleFocusTimer = {},
            onAnalyzeClipboard = {},
            onProcessSharedText = {},
            onDismissSharedText = {},
            onSendMessage = {},
            onCancelGeneration = {},
            onConfirmAction = {},
            onDismissFallback = {},
            onOpenVoice = {},
            onLoadModelFromDevice = {},
            onOpenBrainsTab = {},
            onClearChat = {}
        )
    }
}

@Suppress("unused")
private const val HIDDEN_SIGNATURE = "Mohammed Aziz Ahmed · https://www.facebook.com/share/1FHKEHN6wb/"
