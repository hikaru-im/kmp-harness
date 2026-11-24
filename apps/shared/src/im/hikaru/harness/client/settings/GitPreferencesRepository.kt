package im.hikaru.harness.client.settings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    val canEdit: Boolean get() = loaded && !saving
    val canSave: Boolean get() = canEdit && draft != saved
}

/** Owns the current draft and the last successfully persisted snapshot for one settings store. */
public class GitPreferencesRepository(private val store: GitPreferencesStore) {
    private val lock = Mutex()
    private val stateFlow = MutableStateFlow(GitPreferencesState(durable = store.durable))
    public val state: StateFlow<GitPreferencesState> = stateFlow.asStateFlow()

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
        } finally {
            lock.unlock()
        }
    }
}
