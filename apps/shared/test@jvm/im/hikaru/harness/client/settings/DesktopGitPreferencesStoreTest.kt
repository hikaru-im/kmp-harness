package im.hikaru.harness.client.settings

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopGitPreferencesStoreTest {
    @Test
    fun savesAndReopensAllSupportedPreferencesWithoutTemporaryFiles() = runBlocking {
        val temp = Files.createTempDirectory("git-preferences-test-")
        try {
            val path = temp.resolve("settings").resolve("git-preferences.json")
            val store = DesktopGitPreferencesStore(path)
            assertNull(store.read())
            val first = GitPreferences("topic/", GitReviewDelivery.Separate, "Explain why.\n中文")
            store.write(first)
            assertEquals(first, DesktopGitPreferencesStore(path).read())
            store.write(GitPreferences())
            assertEquals(GitPreferences(), DesktopGitPreferencesStore(path).read())
            assertEquals(listOf(path), Files.list(path.parent).use { it.toList() })
        } finally {
            temp.toFile().deleteRecursively()
        }
        Unit
    }

    @Test
    fun invalidFileIsNotSilentlyOverwrittenByDefaults() = runBlocking {
        val temp = Files.createTempDirectory("git-preferences-test-")
        try {
            val path = temp.resolve("git-preferences.json")
            Files.writeString(path, "{broken")
            val repository = GitPreferencesRepository(DesktopGitPreferencesStore(path))
            repository.load()
            assertTrue(repository.state.value.loadFailed)
            assertFalse(repository.state.value.canEdit)
            repository.save()
            assertEquals("{broken", Files.readString(path))

            Files.writeString(path, """{"branchPrefix":"existing/","futureSetting":true}""")
            repository.load()
            assertEquals(GitPreferences(branchPrefix = "existing/"), repository.state.value.saved)
        } finally {
            temp.toFile().deleteRecursively()
        }
        Unit
    }
}
