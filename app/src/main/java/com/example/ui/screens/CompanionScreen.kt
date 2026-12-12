package com.example.ui.screens

import com.example.ui.theme.*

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
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Menu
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
import com.example.ui.theme.MintSuccess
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
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var personaMenuOpen by remember { mutableStateOf(false) }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var plusMenuOpen by remember { mutableStateOf(false) }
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
        // Minimalist ChatGPT-style Header bar
        Surface(
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Navigation drawer menu button
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("header_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open navigation menu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Center: Active model / status pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .clickable(onClick = onOpenBrainsTab)
                        .testTag("active_brain_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MintSuccess)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = activeBrain?.displayName ?: "Lily · Built-in",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right: Clear chat & Voice chat
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear conversation",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenVoice,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("open_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Open voice conversation",
                            tint = CalmBluePrimary
                        )
                    }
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

        // Conversation list or zero-state minimalist ChatGPT style welcome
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

        // Message composer bar (ChatGPT minimalist pill style)
        Surface(
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Plus / attachment button
                    Box {
                        IconButton(
                            onClick = { plusMenuOpen = true },
                            modifier = Modifier.testTag("composer_plus_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add attachments or actions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = plusMenuOpen,
                            onDismissRequest = { plusMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = CalmBluePrimary) },
                                text = { Text("Load Model from Device...") },
                                onClick = {
                                    plusMenuOpen = false
                                    onLoadModelFromDevice()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.ContentPasteSearch, contentDescription = null, tint = CalmBluePrimary) },
                                text = { Text("Clean & Summarize Clipboard") },
                                onClick = {
                                    plusMenuOpen = false
                                    onAnalyzeClipboard()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Memory, contentDescription = null, tint = CalmBluePrimary) },
                                text = { Text("Manage Brains & Models") },
                                onClick = {
                                    plusMenuOpen = false
                                    onOpenBrainsTab()
                                }
                            )
                        }
                    }

                    // Text Input field
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Ask Lily...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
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
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                            disabledBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                            focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field")
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    if (liveState.isGenerating) {
                        FilledIconButton(
                            onClick = onCancelGeneration,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .size(40.dp)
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
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = if (inputText.isNotBlank()) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                                contentDescription = if (inputText.isNotBlank()) "Send message" else "Start voice chat",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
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
            .widthIn(max = 560.dp)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = "Good day",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(18.dp))

        val suggestions = listOf(
            Triple("Explore local AI models", "Load GGUF/LiteRT-LM brains offline", "Explore offline AI brains"),
            Triple("Organize my daily tasks", "Plan studies, habits, and productivity", "Plan: Organize my daily routine"),
            Triple("Analyze clipboard text", "Clean, format, or summarize notes", "Analyze my clipboard content")
        )

        suggestions.forEach { (title, subtitle, prompt) ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clickable { onPickPrompt(prompt) }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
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
            onClearChat = {},
            onOpenDrawer = {}
        )
    }
}

@Suppress("unused")
private const val HIDDEN_SIGNATURE = "Mohammed Aziz Ahmed · https://www.facebook.com/share/1FHKEHN6wb/"
