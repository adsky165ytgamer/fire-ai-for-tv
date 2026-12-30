package Com.fire_AI.`in`.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import Com.fire_AI.`in`.FireAiTvApplication
import Com.fire_AI.`in`.data.Author
import Com.fire_AI.`in`.data.ChatMessage
import Com.fire_AI.`in`.data.Conversation
import Com.fire_AI.`in`.data.ConversationStore
import Com.fire_AI.`in`.data.ConversationSummary
import Com.fire_AI.`in`.data.GeminiClient
import Com.fire_AI.`in`.data.GeminiError
import Com.fire_AI.`in`.data.KeyVault
import Com.fire_AI.`in`.data.SettingsStore
import Com.fire_AI.`in`.launcher.LauncherAppCatalog
import Com.fire_AI.`in`.launcher.LauncherAppEntry
import Com.fire_AI.`in`.launcher.LauncherToolExecutor
import com.fireai.core.model.BoundedStreamBuffer
import com.fireai.core.model.PendingActionProposal
import com.fireai.core.model.StreamPhase
import com.fireai.core.model.StreamTail
import com.fireai.core.model.ToolCallParser
import com.fireai.core.model.ToolResult
import com.fireai.core.model.TranscriptLimits
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isStreaming: Boolean = false,
    val hasKey: Boolean = false,
    val model: String = "",
    val history: List<ConversationSummary> = emptyList(),
    val apps: List<LauncherAppEntry> = emptyList(),
    val pendingProposal: PendingActionProposal? = null,
    val toolStatus: String? = null,
)

class ChatViewModel(app: Application) : AndroidViewModel(app) {

    private val client = GeminiClient(
        http = (app as? FireAiTvApplication)?.httpClient ?: com.fireai.core.network.LowRamHttp.createClient()
    )
    private val vault = KeyVault(app)
    private val settings = SettingsStore(app)
    private val store = ConversationStore(app)

    private val ids = AtomicLong(0)
    private var conversationId = UUID.randomUUID().toString()
    private var title: String? = null
    private var streamJob: Job? = null
    private var epoch = 0
    private var tailRevision = 0L

    private val _state = MutableStateFlow(ChatUiState(hasKey = vault.hasKey(), model = settings.model))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    /** Isolated tail-only stream state so completed LazyColumn items never recompose per token. */
    private val _streamTail = MutableStateFlow(StreamTail())
    val streamTail: StateFlow<StreamTail> = _streamTail.asStateFlow()

    init {
        refreshApps()
    }

    fun refreshApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = runCatching { LauncherAppCatalog.queryInstalledApps(getApplication()) }.getOrDefault(emptyList())
            _state.update { it.copy(apps = list) }
        }
    }

    fun confirmPendingProposal(executor: LauncherToolExecutor) {
        val proposal = _state.value.pendingProposal ?: return
        _state.update { it.copy(pendingProposal = null) }
        val result = executor.execute(proposal.action)
        val statusMsg = when (result) {
            is ToolResult.Success -> result.message
            is ToolResult.FallbackToSettings -> result.message
            is ToolResult.Denied -> result.reason
            is ToolResult.Error -> result.message
            is ToolResult.NeedsConfirmation -> null
        }
        _state.update { it.copy(toolStatus = statusMsg) }
    }

    fun dismissPendingProposal() {
        _state.update { it.copy(pendingProposal = null, toolStatus = null) }
    }

    /** Call when returning from Models or Settings. */
    fun refreshSettings() {
        _state.update { it.copy(hasKey = vault.hasKey(), model = settings.model) }
    }

    fun refreshHistory() {
        viewModelScope.launch {
            val list = runCatching { store.list() }.getOrDefault(emptyList())
            _state.update { it.copy(history = list) }
        }
    }

    /** Returns true when the message was accepted, so the UI can clear its input box. */
    fun send(text: String): Boolean {
        val prompt = text.trim()
        if (prompt.isEmpty() || _state.value.isStreaming) return false
        if (!preflight()) return false
        _state.update { it.copy(messages = (it.messages + msg(Author.User, prompt)).takeLast(MAX_MESSAGES)) }
        startStream()
        return true
    }

    /** Drops the last reply and asks again with the same prompt and the same model. */
    fun regenerate() {
        val s = _state.value
        if (s.isStreaming) return
        val idx = s.messages.indexOfLast { it.author == Author.User && !it.isError }
        if (idx < 0 || !preflight()) return
        _state.update { it.copy(messages = it.messages.take(idx + 1)) }
        startStream()
    }

    fun stop() {
        streamJob?.cancel()
    }

    fun newChat() {
        epoch++
        streamJob?.cancel()
        streamJob = null
        conversationId = UUID.randomUUID().toString()
        title = null
        _streamTail.value = StreamTail(epoch = epoch)
        _state.update { it.copy(messages = emptyList(), isStreaming = false) }
    }

    /** Clears the open conversation and deletes its saved copy. */
    fun clearConversation() {
        val id = conversationId
        newChat()
        viewModelScope.launch {
            runCatching { store.delete(id) }
            refreshHistory()
        }
    }

    fun openConversation(id: String) {
        viewModelScope.launch {
            val c = store.load(id) ?: return@launch
            epoch++
            streamJob?.cancel()
            streamJob = null
            conversationId = c.id
            title = c.title
            _streamTail.value = StreamTail(epoch = epoch)
            _state.update {
                it.copy(
                    messages = c.messages.map { m -> m.copy(id = ids.incrementAndGet()) }.takeLast(MAX_MESSAGES),
                    isStreaming = false,
                )
            }
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        val t = newTitle.trim().take(80)
        if (t.isEmpty()) return
        if (id == conversationId) title = t
        viewModelScope.launch {
            runCatching { store.rename(id, t) }
            refreshHistory()
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            runCatching { store.delete(id) }
            if (id == conversationId) newChat()
            refreshHistory()
        }
    }

    override fun onCleared() {
        streamJob?.cancel()
        streamJob = null
        _streamTail.value = StreamTail(epoch = ++epoch)
        super.onCleared()
    }

    // ---- internals ----

    /** Shows an honest message instead of sending when the app isn't set up. */
    private fun preflight(): Boolean {
        val error: GeminiError = when {
            !vault.hasKey() -> GeminiError.MissingKey()
            settings.model.isBlank() -> GeminiError.NoModel()
            else -> return true
        }
        _state.update {
            it.copy(
                hasKey = vault.hasKey(),
                model = settings.model,
                messages = (it.messages + msg(Author.Model, error.message.orEmpty(), true)).takeLast(MAX_MESSAGES),
            )
        }
        return false
    }

    private fun startStream() {
        val requestMessages = _state.value.messages.filter { !it.isError }.takeLast(HISTORY_MESSAGES)
        val myEpoch = epoch
        tailRevision = 0L
        _streamTail.value = StreamTail(epoch = myEpoch, revision = 0L, text = "", phase = StreamPhase.Connecting)
        _state.update { it.copy(isStreaming = true, hasKey = true, model = settings.model) }

        streamJob = viewModelScope.launch {
            val buffer = BoundedStreamBuffer(TranscriptLimits.MAX_TAIL_CHARS)
            var lastEmit = 0L
            try {
                val key = withContext(Dispatchers.IO) { vault.load() } ?: throw GeminiError.MissingKey()
                val model = settings.model
                val temperature = settings.temperature
                val replies = if (settings.streaming) {
                    client.streamReply(key, model, requestMessages, temperature)
                } else {
                    flow { emit(client.generateReply(key, model, requestMessages, temperature)) }
                }
                replies.collect { chunk ->
                    buffer.append(chunk)
                    // Publish at most ~12.5 times a second so weak TV GPUs are not flooded.
                    val now = SystemClock.uptimeMillis()
                    if (now - lastEmit >= EMIT_INTERVAL_MS) {
                        val snapshot = buffer.snapshotIfDirty()
                        if (snapshot != null) {
                            lastEmit = now
                            _streamTail.value = StreamTail(
                                epoch = myEpoch,
                                revision = ++tailRevision,
                                text = snapshot,
                                phase = StreamPhase.Streaming,
                                truncated = buffer.wasTruncated,
                            )
                        }
                    }
                }
                commit(buffer.buildFinalAndClear(), null, myEpoch)
            } catch (e: CancellationException) {
                commit(buffer.buildFinalAndClear(), null, myEpoch) // keep whatever arrived before Stop
                throw e
            } catch (e: GeminiError) {
                commit(buffer.buildFinalAndClear(), e.message, myEpoch)
            } catch (e: Exception) {
                commit(buffer.buildFinalAndClear(), GeminiError.Other("").message, myEpoch)
            }
        }
    }

    private fun commit(replyRaw: String, errorText: String?, myEpoch: Int) {
        if (myEpoch != epoch) return
        val trimmed = replyRaw.trim()
        val parsed = if (trimmed.isNotEmpty()) ToolCallParser.parse(trimmed) else null
        val reply = parsed?.displayText.orEmpty()
        val proposal = parsed?.actions?.firstOrNull()
        _streamTail.value = StreamTail(epoch = myEpoch, revision = ++tailRevision, text = "", phase = StreamPhase.Idle)
        _state.update { s ->
            var list = s.messages
            if (reply.isNotEmpty()) list = list + msg(Author.Model, reply)
            if (errorText != null) list = list + msg(Author.Model, errorText, isError = true)
            s.copy(
                messages = list.takeLast(MAX_MESSAGES),
                isStreaming = false,
                pendingProposal = proposal ?: s.pendingProposal,
            )
        }
        persist()
    }

    private fun persist() {
        val saved = _state.value.messages.filter { !it.isError }
        val first = saved.firstOrNull { it.author == Author.User } ?: return
        val name = title ?: first.text.lineSequence().first().take(60).also { title = it }
        val conv = Conversation(conversationId, name, System.currentTimeMillis(), saved)
        viewModelScope.launch { runCatching { store.save(conv) } }
    }

    private fun msg(author: Author, text: String, isError: Boolean = false) =
        ChatMessage(ids.incrementAndGet(), author, text, isError)

    private companion object {
        const val MAX_MESSAGES = TranscriptLimits.MAX_VISIBLE_MESSAGES
        const val HISTORY_MESSAGES = TranscriptLimits.MAX_CONTEXT_MESSAGES
        const val EMIT_INTERVAL_MS = TranscriptLimits.BATCH_INTERVAL_MS
    }
}
