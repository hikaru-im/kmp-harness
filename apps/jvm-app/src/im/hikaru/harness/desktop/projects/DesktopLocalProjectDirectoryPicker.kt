package im.hikaru.harness.desktop.projects

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Native desktop directory picker returning only folders the user explicitly selected. */
public suspend fun chooseLocalProjectDirectories(): List<String> = withContext(Dispatchers.IO) {
    val isMac = System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)
    var selected: List<File> = emptyList()
    SwingUtilities.invokeAndWait {
        selected = if (isMac) pickDirectoriesMac() else pickDirectoriesSwing()
    }
    selected.mapNotNull { file ->
        runCatching {
            val path = file.toPath().toAbsolutePath().normalize()
            val resolved = runCatching { path.toRealPath() }.getOrDefault(path)
            if (Files.isDirectory(resolved)) resolved.toString() else null
        }.getOrNull()
    }.distinct()
}

private fun pickDirectoriesMac(): List<File> {
    val key = "apple.awt.fileDialogForDirectories"
    val previous = System.getProperty(key)
    System.setProperty(key, "true")
    return try {
        val dialog = FileDialog(null as Frame?, "选择文件夹", FileDialog.LOAD).apply {
            isMultipleMode = true
        }
        dialog.isVisible = true
        val files = dialog.files?.toList().orEmpty()
        if (files.isNotEmpty()) files
        else if (dialog.directory != null && dialog.file != null) listOf(Path.of(dialog.directory, dialog.file).toFile())
        else emptyList()
    } finally {
        if (previous == null) System.clearProperty(key) else System.setProperty(key, previous)
    }
}

private fun pickDirectoriesSwing(): List<File> {
    val chooser = JFileChooser().apply {
        dialogTitle = "选择文件夹"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        isMultiSelectionEnabled = true
        isAcceptAllFileFilterUsed = false
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFiles?.toList().orEmpty().ifEmpty { listOfNotNull(chooser.selectedFile) }
    } else {
        emptyList()
    }
}
