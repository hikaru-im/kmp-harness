package im.hikaru.harness.client.settings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

public interface GitPreferencesStore {
    public val durable: Boolean
    public suspend fun read(): GitPreferences?
    public suspend fun write(preferences: GitPreferences)
}

public class MemoryGitPreferencesStore(initial: GitPreferences? = null) : GitPreferencesStore {
    override val durable: Boolean = false
    private var value = initial
    override suspend fun read(): GitPreferences? = value
    override suspend fun write(preferences: GitPreferences) { value = preferences }
}

public data class GitPreferencesState(
    val saved: GitPreferences = GitPreferences(),
    val draft: GitPreferences = saved,
    val durable: Boolean = false,
    val loading: Boolean = true,
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false,
) {
    val canEdit: Boolean get() = loaded
    val canSave: Boolean get() = canEdit && !saving && draft != saved
}

/** Owns the current draft and the last successfully persisted snapshot for one settings store. */
public class GitPreferencesRepository(private val store: GitPreferencesStore) {
    private val lock = Mutex()
    private val stateFlow = MutableStateFlow(GitPreferencesState(durable = store.durable))
    public val state: StateFlow<GitPreferencesState> = stateFlow.asStateFlow()
    private val autosaveLifecycle = Mutex()
    private var autosaveClients = 0
    private var autosaveScope: CoroutineScope? = null
    private var autosaveWorker: Job? = null

    /** Holds an application-root lease, sharing one worker across panes until the last root leaves. */
    public suspend fun autosave() {
        val context = currentCoroutineContext()
        autosaveLifecycle.withLock {
            if (autosaveClients == 0) {
                // No individual pane owns the worker's Job. Its last lease performs cancellation.
                val scope = CoroutineScope(context.minusKey(Job))
                autosaveScope = scope
                autosaveWorker = scope.launch { autosaveDrafts() }
            }
            autosaveClients++
        }
        try {
            awaitCancellation()
        } finally {
            withContext(NonCancellable) {
                autosaveLifecycle.withLock {
                    autosaveClients--
                    if (autosaveClients == 0) {
                        autosaveWorker?.cancelAndJoin()
                        autosaveScope?.cancel()
                        autosaveWorker = null
                        autosaveScope = null
                    }
                }
            }
        }
    }

    private suspend fun autosaveDrafts() {
        while (currentCoroutineContext().isActive) {
            val pending = stateFlow.first { it.canSave && !it.saveFailed }
            // Only the quiet-period wait is restarted by edits, never an in-flight store write.
            val interrupted = withTimeoutOrNull(400) {
                stateFlow.first { it.draft != pending.draft || it.saving || it.saveFailed }
            }
            if (interrupted != null) continue
            lock.withLock {
                if (!stateFlow.value.saveFailed) saveDraft()
            }
        }
    }

    /** Loads once successfully. Calling again after a failure retries, without replacing storage. */
    public suspend fun load(): Unit = lock.withLock {
        if (stateFlow.value.loaded) return@withLock
        stateFlow.update { it.copy(loading = true, loadFailed = false) }
        try {
            val preferences = store.read() ?: GitPreferences()
            stateFlow.update { it.copy(saved = preferences, draft = preferences, loaded = true) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            stateFlow.update { it.copy(loadFailed = true) }
        } finally {
            stateFlow.update { it.copy(loading = false) }
        }
    }

    public fun setBranchPrefix(value: String): Unit = edit { it.copy(branchPrefix = value) }
    public fun setReviewDelivery(value: GitReviewDelivery): Unit = edit { it.copy(reviewDelivery = value) }
    public fun setCommitInstructions(value: String): Unit = edit { it.copy(commitInstructions = value) }

    /** Re-enables the root-owned worker without tying its retry write to the settings page. */
    public fun retrySave() {
        stateFlow.update { if (it.saveFailed) it.copy(saveFailed = false) else it }
    }

    private fun edit(transform: (GitPreferences) -> GitPreferences) {
        stateFlow.update { current ->
            if (!current.canEdit) current else {
                val draft = transform(current.draft)
                if (draft == current.draft) current else current.copy(draft = draft, saveFailed = false)
            }
        }
    }

    /** Saves one dirty draft. Failed writes keep the draft editable and eligible for retry. */
    public suspend fun save() {
        if (!lock.tryLock()) return
        try {
            saveDraft()
        } finally {
            lock.unlock()
        }
    }

    /** Caller holds [lock]; edits may advance draft while this saved snapshot is being written. */
    private suspend fun saveDraft() {
        val before = stateFlow.getAndUpdate { if (it.canSave) it.copy(saving = true, saveFailed = false) else it }
        if (!before.canSave) return
        try {
            store.write(before.draft)
            stateFlow.update { it.copy(saved = before.draft) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            stateFlow.update { it.copy(saveFailed = true) }
        } finally {
            stateFlow.update { it.copy(saving = false) }
        }
    }
}
