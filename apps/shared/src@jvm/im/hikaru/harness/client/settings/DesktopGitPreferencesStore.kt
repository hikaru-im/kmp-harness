package im.hikaru.harness.client.settings

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

public class DesktopGitPreferencesStore(private val path: Path) : GitPreferencesStore {
    override val durable: Boolean = true
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    override suspend fun read(): GitPreferences? = withContext(Dispatchers.IO) {
        val contents = try {
            Files.readString(path)
        } catch (_: NoSuchFileException) {
            return@withContext null
        }
        json.decodeFromString<GitPreferences>(contents)
    }

    override suspend fun write(preferences: GitPreferences): Unit = withContext(Dispatchers.IO) {
        val target = path.toAbsolutePath()
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, ".git-preferences-", ".tmp")
        try {
            Files.writeString(temporary, json.encodeToString(preferences))
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
