package im.hikaru.harness.client.settings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GitPreferencesRepositoryTest {
    @Test
    fun loadIsIdempotentAndOnlyDirtyDraftsAreWritten() = runBlocking {
        val store = RecordingStore()
        val repository = GitPreferencesRepository(store)
        repository.setBranchPrefix("too-early/")
        repository.save()
        repository.load()
        repository.load()
        assertEquals(1, store.reads)
        assertEquals(GitPreferences(), repository.state.value.draft)
        assertTrue(repository.state.value.durable)
        assertFalse(repository.state.value.canSave)

        repository.setBranchPrefix("topic/")
        repository.setReviewDelivery(GitReviewDelivery.Separate)
        repository.setCommitInstructions("Include the reason.\nMention tests.")
        val expected = GitPreferences("topic/", GitReviewDelivery.Separate, "Include the reason.\nMention tests.")
        assertEquals(expected, repository.state.value.draft)
        assertNull(store.value)
        repository.save()
        repository.save()
        assertEquals(listOf(expected), store.writes)
        assertEquals(expected, repository.state.value.saved)
        assertFalse(repository.state.value.canSave)

        repository.setBranchPrefix("different/")
        repository.setBranchPrefix("topic/")
        assertFalse(repository.state.value.canSave)
    }

    @Test
    fun failedLoadPreventsOverwritingAndRetryLoadsTheExistingValue() = runBlocking {
        val saved = GitPreferences(branchPrefix = "previous/")
        val store = RecordingStore(saved).apply { failRead = true }
        val repository = GitPreferencesRepository(store)
        repository.load()
        assertTrue(repository.state.value.loadFailed)
        assertFalse(repository.state.value.loading)
        assertFalse(repository.state.value.canEdit)
        repository.setBranchPrefix("not-written/")
        repository.save()
        assertTrue(store.writes.isEmpty())

        store.failRead = false
        repository.load()
        assertFalse(repository.state.value.loadFailed)
        assertTrue(repository.state.value.canEdit)
        assertEquals(saved, repository.state.value.draft)
    }

    @Test
    fun failedSaveKeepsLastSavedValueAndCanRetryTheSameDraft() = runBlocking {
        val saved = GitPreferences(branchPrefix = "previous/")
        val store = RecordingStore(saved).apply { failWrite = true }
        val repository = GitPreferencesRepository(store)
        repository.load()
        repository.setBranchPrefix("next/")
        repository.save()
        assertEquals(saved, store.value)
        assertEquals(saved, repository.state.value.saved)
        assertEquals("next/", repository.state.value.draft.branchPrefix)
        assertTrue(repository.state.value.canSave)
        assertTrue(repository.state.value.saveFailed)

        store.failWrite = false
        repository.save()
        assertEquals("next/", store.value?.branchPrefix)
        assertFalse(repository.state.value.canSave)
        assertFalse(repository.state.value.saveFailed)
    }

    @Test
    fun pendingSaveIgnoresConcurrentSavesAndCancellationLeavesDraftRetryable() = runBlocking {
        val store = RecordingStore().apply { gate = CompletableDeferred() }
        val repository = GitPreferencesRepository(store)
        repository.load()
        repository.setBranchPrefix("topic/")
        val save = launch { repository.save() }
        store.started.await()
        assertTrue(repository.state.value.saving)
        assertTrue(repository.state.value.canEdit)
        repository.save()
        repository.setBranchPrefix("latest/")
        save.cancelAndJoin()
        assertFalse(repository.state.value.saving)
        assertTrue(repository.state.value.canSave)
        assertFalse(repository.state.value.saveFailed)
        assertEquals("latest/", repository.state.value.draft.branchPrefix)
        assertTrue(store.writes.isEmpty())

        store.gate = null
        repository.save()
        assertEquals(listOf(GitPreferences(branchPrefix = "latest/")), store.writes)
    }

    @Test
    fun autosaveDebouncesEditsAndPreservesTheLatestDraftDuringASuspendingWrite() = runBlocking {
        val store = RecordingStore().apply { gate = CompletableDeferred() }
        val repository = GitPreferencesRepository(store)
        repository.load()
        val autosave = launch(start = CoroutineStart.UNDISPATCHED) { repository.autosave() }
        try {
            repository.setBranchPrefix("first/")
            delay(250)
            repository.setBranchPrefix("coalesced/")
            delay(250)
            assertFalse(store.started.isCompleted)
            withTimeout(5_000) { store.started.await() }
            assertTrue(repository.state.value.saving)
            assertTrue(repository.state.value.canEdit)
            repository.setBranchPrefix("latest/")
            store.gate!!.complete(Unit)
            withTimeout(5_000) {
                repository.state.first { !it.saving && it.saved.branchPrefix == "latest/" }
            }
            assertEquals(listOf("coalesced/", "latest/"), store.writes.map { it.branchPrefix })
            assertFalse(repository.state.value.canSave)
        } finally {
            autosave.cancelAndJoin()
        }
    }

    @Test
    fun failedAutosaveWaitsForExplicitRetryOrAnotherEdit() = runBlocking {
        val store = RecordingStore().apply { failWrite = true }
        val repository = GitPreferencesRepository(store)
        repository.load()
        val autosave = launch(start = CoroutineStart.UNDISPATCHED) { repository.autosave() }
        try {
            repository.setBranchPrefix("retry/")
            withTimeout(5_000) { repository.state.first { it.saveFailed } }
            delay(850)
            assertEquals(1, store.attempts)
            assertEquals("retry/", repository.state.value.draft.branchPrefix)
            store.failWrite = false
            repository.retrySave()
            withTimeout(5_000) { repository.state.first { !it.saving && it.saved.branchPrefix == "retry/" } }
            assertEquals("retry/", repository.state.value.saved.branchPrefix)

            store.failWrite = true
            repository.setBranchPrefix("failed-again/")
            withTimeout(5_000) { repository.state.first { it.saveFailed } }
            store.failWrite = false
            repository.setBranchPrefix("edited-retry/")
            withTimeout(5_000) {
                repository.state.first { !it.saving && it.saved.branchPrefix == "edited-retry/" }
            }
            assertEquals(4, store.attempts)
            assertEquals(listOf("retry/", "edited-retry/"), store.writes.map { it.branchPrefix })
        } finally {
            autosave.cancelAndJoin()
        }
    }

    @Test
    fun sharedRootLeasesKeepTheWorkerAliveWhenOneRootLeaves() = runBlocking {
        val store = RecordingStore().apply { gate = CompletableDeferred() }
        val repository = GitPreferencesRepository(store)
        repository.load()
        val firstRoot = launch(start = CoroutineStart.UNDISPATCHED) { repository.autosave() }
        val secondRoot = launch(start = CoroutineStart.UNDISPATCHED) { repository.autosave() }
        var thirdRoot: kotlinx.coroutines.Job? = null
        try {
            repository.setBranchPrefix("shared/")
            firstRoot.cancelAndJoin() // A different root still owns the pending debounce.
            withTimeout(5_000) { store.started.await() }
            thirdRoot = launch(start = CoroutineStart.UNDISPATCHED) { repository.autosave() }
            secondRoot.cancelAndJoin() // Nor may that root cancel the shared in-flight write.
            assertTrue(repository.state.value.saving)
            store.gate!!.complete(Unit)
            withTimeout(5_000) {
                repository.state.first { !it.saving && it.saved.branchPrefix == "shared/" }
            }
            assertEquals(listOf("shared/"), store.writes.map { it.branchPrefix })
            assertEquals(1, store.attempts)
        } finally {
            firstRoot.cancelAndJoin()
            secondRoot.cancelAndJoin()
            thirdRoot?.cancelAndJoin()
        }
    }

    private class RecordingStore(var value: GitPreferences? = null) : GitPreferencesStore {
        override val durable = true
        var reads = 0
        var failRead = false
        var failWrite = false
        var attempts = 0
        val writes = mutableListOf<GitPreferences>()
        val started = CompletableDeferred<Unit>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun read(): GitPreferences? {
            reads++
            check(!failRead)
            return value
        }

        override suspend fun write(preferences: GitPreferences) {
            attempts++
            started.complete(Unit)
            gate?.await()
            check(!failWrite)
            writes.add(preferences)
            value = preferences
        }
    }
}
