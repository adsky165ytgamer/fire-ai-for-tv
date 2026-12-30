package Com.fire_AI.`in`.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import Com.fire_AI.`in`.data.Author
import Com.fire_AI.`in`.data.ChatMessage
import Com.fire_AI.`in`.launcher.LauncherAppCatalog
import Com.fire_AI.`in`.launcher.LauncherAppEntry
import Com.fire_AI.`in`.launcher.LauncherToolExecutor
import Com.fire_AI.`in`.ui.components.MarkdownText
import Com.fire_AI.`in`.ui.components.TextEntry
import Com.fire_AI.`in`.ui.components.TvPrimaryButton
import Com.fire_AI.`in`.ui.components.TvTonalButton
import Com.fire_AI.`in`.ui.components.rememberVoiceInput
import com.fireai.core.model.PaneTarget
import com.fireai.core.model.PendingActionProposal
import com.fireai.core.model.ScrollDirection
import com.fireai.core.model.StreamTail
import com.fireai.tv.input.FocusGroupHost
import com.fireai.tv.input.FocusSlot
import com.fireai.tv.input.TvInteractiveSurface
import com.fireai.tv.input.TvSurfaceTokens
import com.fireai.tv.input.pointerWheelScroll
import com.fireai.tv.input.rememberFocusRegistry
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private val LauncherSlot = FocusSlot("launcher")
private val SidekickSlot = FocusSlot("sidekick")
private val StarterPrompts = listOf("Open Settings", "Show my apps", "What can you do?")

/**
 * Manual-launch TV-styled launcher with a floating frosted AI sidekick rail.
 * Pure `androidx.tv:tv-material:1.1.0` — zero mobile `material3` or stacked blur passes.
 */
@Composable
fun ChatScreen(
    state: ChatUiState,
    streamTailFlow: StateFlow<StreamTail>,
    isTv: Boolean,
    useFireKeyboard: Boolean,
    autoSendVoice: Boolean,
    onSend: (String) -> Boolean,
    onStop: () -> Unit,
    onNewChat: () -> Unit,
    onConfirmProposal: (LauncherToolExecutor) -> Unit,
    onDismissProposal: () -> Unit,
    onToggleStreamingSetting: (Boolean?) -> Unit,
    onToggleAutoSendVoice: (Boolean?) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val registry = rememberFocusRegistry()
    val gridState = rememberLazyGridState()
    var sidekickVisible by rememberSaveable { mutableStateOf(true) }
    var text by rememberSaveable { mutableStateOf("") }
    var kbOpen by rememberSaveable { mutableStateOf(false) }

    val executor = remember(context) {
        LauncherToolExecutor(
            context = context,
            installedAppsProvider = { state.apps },
            onScroll = { dir, steps ->
                val delta = when (dir) {
                    ScrollDirection.DOWN, ScrollDirection.RIGHT -> 280f * steps
                    ScrollDirection.UP, ScrollDirection.LEFT -> -280f * steps
                }
                scope.launch { gridState.animateScrollBy(delta) }
            },
            onFocusPane = { pane ->
                val slot = when (pane) {
                    PaneTarget.LAUNCHER -> LauncherSlot
                    PaneTarget.SIDEKICK, PaneTarget.INPUT -> SidekickSlot
                }
                if (pane != PaneTarget.LAUNCHER) sidekickVisible = true
                runCatching { registry.requesterFor(slot).requestFocus() }
            },
            onDismissOverlay = { sidekickVisible = false },
            onToggleInternalSetting = { setting, enabled ->
                when (setting) {
                    "streaming" -> { onToggleStreamingSetting(enabled); true }
                    "auto_send_voice", "voice_auto_send" -> { onToggleAutoSendVoice(enabled); true }
                    else -> false
                }
            },
            isScreenCaptureOptIn = { false },
            onCaptureDownscaledPreview = { false },
        )
    }

    BoxWithConstraints(modifier = modifier) {
        val compact = maxWidth < 680.dp

        // On compact portrait phones, Back closes the full-screen Sidekick back to the app grid.
        BackHandler(enabled = compact && sidekickVisible) {
            sidekickVisible = false
        }

        if (compact) {
            Box(Modifier.fillMaxSize()) {
                if (!sidekickVisible) {
                    FocusGroupHost(
                        groupSlot = LauncherSlot,
                        registry = registry,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LauncherPane(
                            apps = state.apps,
                            isTv = isTv,
                            gridState = gridState,
                            sidekickVisible = false,
                            onToggleSidekick = { sidekickVisible = true },
                            onLaunchApp = { entry ->
                                LauncherAppCatalog.resolveLaunchIntent(context, entry.packageName)?.let { intent ->
                                    runCatching { context.startActivity(intent) }
                                }
                            },
                            onOpenSettings = onOpenSettings,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = sidekickVisible,
                    enter = slideInHorizontally(tween(220)) { it / 2 } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(tween(180)) { it / 2 } + fadeOut(tween(150)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    FocusGroupHost(
                        groupSlot = SidekickSlot,
                        registry = registry,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        SidekickRail(
                            state = state,
                            streamTailFlow = streamTailFlow,
                            isTv = isTv,
                            useFireKeyboard = useFireKeyboard,
                            autoSendVoice = autoSendVoice,
                            text = text,
                            onTextChange = { text = it },
                            kbOpen = kbOpen,
                            onKbChange = { kbOpen = it },
                            onSend = onSend,
                            onStop = onStop,
                            onNewChat = onNewChat,
                            onConfirmProposal = { onConfirmProposal(executor) },
                            onDismissProposal = onDismissProposal,
                            onOpenHistory = onOpenHistory,
                            onOpenModels = onOpenModels,
                            onOpenSettings = onOpenSettings,
                            onHideSidekick = { sidekickVisible = false },
                        )
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                FocusGroupHost(
                    groupSlot = LauncherSlot,
                    registry = registry,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    LauncherPane(
                        apps = state.apps,
                        isTv = isTv,
                        gridState = gridState,
                        sidekickVisible = sidekickVisible,
                        onToggleSidekick = { sidekickVisible = !sidekickVisible },
                        onLaunchApp = { entry ->
                            LauncherAppCatalog.resolveLaunchIntent(context, entry.packageName)?.let { intent ->
                                runCatching { context.startActivity(intent) }
                            }
                        },
                        onOpenSettings = onOpenSettings,
                    )
                }

                AnimatedVisibility(
                    visible = sidekickVisible,
                    enter = slideInHorizontally(tween(220)) { it / 3 } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(tween(180)) { it / 3 } + fadeOut(tween(150)),
                    modifier = Modifier.width(if (isTv) 440.dp else 360.dp).fillMaxHeight(),
                ) {
                    FocusGroupHost(
                        groupSlot = SidekickSlot,
                        registry = registry,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        SidekickRail(
                            state = state,
                            streamTailFlow = streamTailFlow,
                            isTv = isTv,
                            useFireKeyboard = useFireKeyboard,
                            autoSendVoice = autoSendVoice,
                            text = text,
                            onTextChange = { text = it },
                            kbOpen = kbOpen,
                            onKbChange = { kbOpen = it },
                            onSend = onSend,
                            onStop = onStop,
                            onNewChat = onNewChat,
                            onConfirmProposal = { onConfirmProposal(executor) },
                            onDismissProposal = onDismissProposal,
                            onOpenHistory = onOpenHistory,
                            onOpenModels = onOpenModels,
                            onOpenSettings = onOpenSettings,
                            onHideSidekick = { sidekickVisible = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherPane(
    apps: List<LauncherAppEntry>,
    isTv: Boolean,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    sidekickVisible: Boolean,
    onToggleSidekick: () -> Unit,
    onLaunchApp: (LauncherAppEntry) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val tileTokens = remember(scheme) {
        TvSurfaceTokens(
            containerColor = Color(0xFF171D26),
            focusedContainerColor = Color(0xFF223247),
            hoveredContainerColor = Color(0xFF1D2633),
            focusBorderColor = scheme.primary,
            hoverBorderColor = scheme.border,
            shape = RoundedCornerShape(18.dp),
            focusScale = 1.03f,
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Fire AI TV", style = MaterialTheme.typography.headlineMedium, color = scheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvTonalButton(onClick = onOpenSettings, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text("Settings")
                }
                TvPrimaryButton(onClick = onToggleSidekick, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text(if (sidekickVisible) "Hide AI" else "Open AI")
                }
            }
        }

        if (apps.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No launchable apps found on this device.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (isTv) 156.dp else 112.dp),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerWheelScroll(onScrollDeltaPx = { dy -> scope.launch { gridState.scrollBy(dy) } }),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(apps, key = { it.packageName }) { app ->
                    TvInteractiveSurface(
                        onClick = { onLaunchApp(app) },
                        tokens = tileTokens,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp),
                    ) { _, _ ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(scheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = app.label.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onPrimaryContainer,
                                )
                            }
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidekickRail(
    state: ChatUiState,
    streamTailFlow: StateFlow<StreamTail>,
    isTv: Boolean,
    useFireKeyboard: Boolean,
    autoSendVoice: Boolean,
    text: String,
    onTextChange: (String) -> Unit,
    kbOpen: Boolean,
    onKbChange: (Boolean) -> Unit,
    onSend: (String) -> Boolean,
    onStop: () -> Unit,
    onNewChat: () -> Unit,
    onConfirmProposal: () -> Unit,
    onDismissProposal: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onHideSidekick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val railShape = RoundedCornerShape(24.dp)
    val itemCount = state.messages.size + if (state.isStreaming) 1 else 0
    val lastIndex = itemCount - 1

    LaunchedEffect(state.messages.size, state.isStreaming) {
        if (lastIndex >= 0) listState.animateScrollToItem(lastIndex)
    }

    // Frosted dark card using single translucent layer + 1dp border (no stacked blur passes)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(railShape)
            .background(Color(0xE8131922))
            .border(1.dp, Color(0x339FCAFF), railShape)
            .padding(16.dp)
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header with lightweight pulsing orb + quick actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SidekickOrb(active = state.isStreaming, color = scheme.primary)
                    Column {
                        Text("Sidekick", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                        Text(
                            text = when {
                                !state.hasKey -> "Set API key"
                                state.model.isBlank() -> "Pick model"
                                else -> state.model
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.hasKey && state.model.isNotBlank()) scheme.onSurfaceVariant else scheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TvTonalButton(onClick = onNewChat, modifier = Modifier.heightIn(min = 38.dp)) { Text("New") }
                    TvTonalButton(onClick = onHideSidekick, modifier = Modifier.heightIn(min = 38.dp)) { Text("×") }
                }
            }

            // Quick nav row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TvTonalButton(onClick = onOpenHistory, modifier = Modifier.weight(1f).heightIn(min = 38.dp)) { Text("History") }
                TvTonalButton(onClick = onOpenModels, modifier = Modifier.weight(1f).heightIn(min = 38.dp)) { Text("Models") }
                TvTonalButton(onClick = onOpenSettings, modifier = Modifier.weight(1f).heightIn(min = 38.dp)) { Text("Key") }
            }

            // Pending confirmation banner for side-effecting JSON tool proposals
            state.pendingProposal?.let { proposal ->
                ConfirmationBanner(
                    proposal = proposal,
                    onConfirm = onConfirmProposal,
                    onDismiss = onDismissProposal,
                )
            }

            state.toolStatus?.let { status ->
                Text(status, style = MaterialTheme.typography.labelMedium, color = scheme.primary, maxLines = 2)
            }

            // Transcript or starter chips
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerWheelScroll(onScrollDeltaPx = { dy -> scope.launch { listState.scrollBy(dy) } })
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.DirectionDown -> if (listState.canScrollForward) {
                                scope.launch { listState.animateScrollBy(220f) }; true
                            } else false
                            Key.DirectionUp -> if (listState.canScrollBackward) {
                                scope.launch { listState.animateScrollBy(-220f) }; true
                            } else false
                            else -> false
                        }
                    }
                    .focusable(),
            ) {
                if (itemCount == 0) {
                    StarterChipsColumn(
                        hasKey = state.hasKey,
                        onOpenSettings = onOpenSettings,
                        onPickPrompt = { prompt ->
                            if (!onSend(prompt)) onTextChange(prompt)
                        },
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.messages, key = { it.id }) { MessageBubble(it) }
                        if (state.isStreaming) {
                            item(key = "streaming") {
                                StreamingTailItem(
                                    streamTailFlow = streamTailFlow,
                                    onTailGrow = {
                                        if (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index == lastIndex) {
                                            scope.launch { listState.scrollBy(10_000f) }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            InputArea(
                isTv = isTv,
                useFireKeyboard = useFireKeyboard,
                autoSendVoice = autoSendVoice,
                isStreaming = state.isStreaming,
                text = text,
                onTextChange = onTextChange,
                kbOpen = kbOpen,
                onKbChange = onKbChange,
                onSend = onSend,
                onStop = onStop,
            )
        }
    }
}

@Composable
private fun SidekickOrb(active: Boolean, color: Color) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = if (active) 1.18f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 650 else 1800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orbPulse",
    )
    Box(
        modifier = Modifier
            .size(16.dp)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color.White, color, Color(0x441B4A7A)))),
    )
}

@Composable
private fun StarterChipsColumn(
    hasKey: Boolean,
    onOpenSettings: () -> Unit,
    onPickPrompt: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val chipTokens = remember(scheme) {
        TvSurfaceTokens(
            containerColor = scheme.surfaceVariant,
            focusedContainerColor = scheme.primaryContainer,
            hoveredContainerColor = Color(0xFF2B323C),
            focusBorderColor = scheme.primary,
            hoverBorderColor = scheme.border,
            shape = RoundedCornerShape(14.dp),
            focusScale = 1.02f,
        )
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        if (!hasKey) {
            Text("Add your BYOK Gemini key in Settings.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            TvPrimaryButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)) {
                Text("Open Settings")
            }
        } else {
            Text("Try asking:", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            StarterPrompts.forEach { prompt ->
                TvInteractiveSurface(
                    onClick = { onPickPrompt(prompt) },
                    tokens = chipTokens,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                ) { _, _ ->
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfirmationBanner(
    proposal: PendingActionProposal,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = scheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Confirm action: ${proposal.summary}",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onPrimaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvPrimaryButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 40.dp)) { Text("Confirm") }
                TvTonalButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 40.dp)) { Text("Dismiss") }
            }
        }
    }
}

@Composable
private fun StreamingTailItem(
    streamTailFlow: StateFlow<StreamTail>,
    onTailGrow: () -> Unit,
) {
    val tail by streamTailFlow.collectAsStateWithLifecycle()
    LaunchedEffect(tail.text.length / 60) {
        if (tail.isActive) onTailGrow()
    }
    StreamingBubble(tail.text)
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.author == Author.User
    val colors = MaterialTheme.colorScheme
    val container = when {
        message.isError -> colors.errorContainer
        isUser -> colors.primaryContainer
        else -> colors.surfaceVariant
    }
    val content = when {
        message.isError -> colors.onErrorContainer
        isUser -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    val shape = if (isUser) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)

    Box(Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            modifier = Modifier.widthIn(max = 380.dp),
            shape = shape,
            colors = SurfaceDefaults.colors(containerColor = container),
        ) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (isUser || message.isError) {
                    Text(message.text, style = MaterialTheme.typography.bodyMedium, color = content)
                } else {
                    MarkdownText(message.text)
                }
            }
        }
    }
}

@Composable
private fun StreamingBubble(text: String) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Surface(
            modifier = Modifier.widthIn(max = 380.dp),
            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.surfaceVariant),
        ) {
            Text(
                text = if (text.isEmpty()) "Thinking..." else text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (text.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun InputArea(
    isTv: Boolean,
    useFireKeyboard: Boolean,
    autoSendVoice: Boolean,
    isStreaming: Boolean,
    text: String,
    onTextChange: (String) -> Unit,
    kbOpen: Boolean,
    onKbChange: (Boolean) -> Unit,
    onSend: (String) -> Boolean,
    onStop: () -> Unit,
) {
    val context = LocalContext.current

    fun submit() {
        val t = text.trim()
        if (t.isNotEmpty() && !isStreaming && onSend(t)) {
            onTextChange("")
            onKbChange(false)
        }
    }

    val voice = rememberVoiceInput { result ->
        val merged = (text + " " + result).trim()
        if (autoSendVoice && onSend(merged)) onTextChange("") else onTextChange(merged)
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voice.start() else voice.report("Microphone permission was denied.")
    }
    val onMic: () -> Unit = {
        when {
            voice.listening -> voice.stop()
            !voice.available -> voice.report("Voice typing isn't available on this device.")
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> voice.start()
            else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val status = if (voice.listening) "Listening... ${voice.partial}".trim() else voice.message
        if (status != null) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextEntry(
            value = text,
            onValueChange = onTextChange,
            placeholder = "Ask or command...",
            useFireKeyboard = useFireKeyboard,
            isTv = isTv,
            keyboardVisible = kbOpen,
            onKeyboardVisibleChange = onKbChange,
            onSubmit = ::submit,
            submitLabel = "Send",
            trailing = {
                TvTonalButton(onClick = onMic, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (voice.listening) "Stop" else "Mic")
                }
                TvPrimaryButton(
                    onClick = { if (isStreaming) onStop() else submit() },
                    enabled = isStreaming || text.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(if (isStreaming) "Stop" else "Send") }
            },
        )
    }
}
