package im.hikaru.harness.client.conversation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** A file selected for the next prompt. The path remains local to its owning Host. */
public data class ComposerAttachment(
    val id: String,
    val path: String,
    val name: String,
    val sizeBytes: Long,
) {
    init {
        require(id.isNotBlank())
        require(path.isNotBlank())
        require(name.isNotBlank())
        require(sizeBytes >= 0)
    }
}

public interface ComposerAttachmentReader {
    public suspend fun read(attachment: ComposerAttachment): String
}

public object UnavailableComposerAttachmentReader : ComposerAttachmentReader {
    override suspend fun read(attachment: ComposerAttachment): String {
        error("本地文件内容读取不可用")
    }
}

public object ComposerAttachmentLimits {
    public const val MaxBytesPerFile: Long = 512 * 1024
    public const val MaxCharactersPerFile: Int = 200_000
    public const val MaxTotalBytes: Long = 2 * 1024 * 1024
    public const val MaxTotalCharacters: Int = 1_000_000
}

internal const val ComposerAttachmentBudgetError = "附件总大小或文本长度超过限制，请移除部分附件"

// Include the list entry, retained attachment metadata and the formatted file wrapper in the budget.
private const val EntryOverheadCharacters = 64

private fun escapedPathLength(value: String): Long = value.sumOf { character ->
    when (character) {
        '&' -> 5L
        '"' -> 6L
        '<', '>' -> 4L
        else -> 1L
    }
}

internal fun composerAttachmentMetadataCharacterCost(attachment: ComposerAttachment): Long =
    EntryOverheadCharacters + attachment.id.length.toLong() + escapedPathLength(attachment.path) +
        escapedPathLength(attachment.name)

public data class MaterializedComposerAttachment(
    val attachment: ComposerAttachment,
    val content: String,
)

public suspend fun materializeComposerAttachments(
    attachments: List<ComposerAttachment>,
    reader: ComposerAttachmentReader,
): List<MaterializedComposerAttachment> = withContext(Dispatchers.Default) {
    var remainingBytes = ComposerAttachmentLimits.MaxTotalBytes
    var remainingCharacters = ComposerAttachmentLimits.MaxTotalCharacters.toLong()
    for (attachment in attachments) {
        ensureActive()
        require(attachment.sizeBytes <= ComposerAttachmentLimits.MaxBytesPerFile) {
            "文件 ${attachment.name} 超过大小限制"
        }
        remainingBytes -= attachment.sizeBytes
        remainingCharacters -= composerAttachmentMetadataCharacterCost(attachment)
        require(remainingBytes >= 0 && remainingCharacters >= 0) { ComposerAttachmentBudgetError }
    }

    buildList {
        for (attachment in attachments) {
            ensureActive()
            val content = reader.read(attachment)
            require(content.length <= ComposerAttachmentLimits.MaxCharactersPerFile) {
                "文件 ${attachment.name} 超过文本长度限制"
            }
            val contentBytes = content.encodeToByteArray().size.toLong()
            require(contentBytes <= ComposerAttachmentLimits.MaxBytesPerFile) {
                "文件 ${attachment.name} 超过大小限制"
            }
            // The selected size may be stale; also account for what was actually read.
            remainingBytes -= maxOf(0L, contentBytes - attachment.sizeBytes)
            remainingCharacters -= content.length
            require(remainingBytes >= 0 && remainingCharacters >= 0) { ComposerAttachmentBudgetError }
            add(MaterializedComposerAttachment(attachment, content))
        }
    }
}

/** Keeps the existing text-only Message/ContentBlock transport while preserving clear file boundaries. */
public fun formatComposerPrompt(
    draft: String,
    attachments: List<MaterializedComposerAttachment>,
): String {
    if (attachments.isEmpty()) return draft
    return formatComposerPromptWithAttachments(draft, composerDraftUtf8Bytes(draft), attachments)
}

internal suspend fun formatComposerPrompt(
    draft: String,
    attachments: List<ComposerAttachment>,
    reader: ComposerAttachmentReader,
): String {
    if (attachments.isEmpty()) return draft
    val draftBytes = composerDraftUtf8Bytes(draft)
    return formatComposerPromptWithAttachments(draft, draftBytes, materializeComposerAttachments(attachments, reader))
}

// Match the platform encoder's replacement for a malformed UTF-16 code unit.
private val UnpairedSurrogateUtf8Bytes = "\uD800".encodeToByteArray().size

private fun composerDraftUtf8Bytes(draft: String): Long {
    require(draft.length <= ComposerAttachmentLimits.MaxTotalCharacters) { ComposerAttachmentBudgetError }
    var bytes = 0L
    var index = 0
    while (index < draft.length) {
        val character = draft[index++]
        bytes += when {
            character.code <= 0x7F -> 1
            character.code <= 0x7FF -> 2
            character.isHighSurrogate() && index < draft.length && draft[index].isLowSurrogate() -> {
                index++
                4
            }
            character in '\uD800'..'\uDFFF' -> UnpairedSurrogateUtf8Bytes
            else -> 3
        }
        require(bytes <= ComposerAttachmentLimits.MaxTotalBytes) { ComposerAttachmentBudgetError }
    }
    return bytes
}

private fun formatComposerPromptWithAttachments(
    draft: String,
    draftBytes: Long,
    attachments: List<MaterializedComposerAttachment>,
): String {
    var chars = draft.length.toLong() + "请参考以下本地文件内容。\n\n\n\n用户请求：\n".length
    var bytes = draftBytes
    for (item in attachments) {
        val path = escapeComposerPath(item.attachment.path)
        val name = escapeComposerPath(item.attachment.name)
        chars += path.length + name.length + item.content.length + 64L
        bytes += path.encodeToByteArray().size + name.encodeToByteArray().size + item.content.encodeToByteArray().size + 64L
    }
    chars += (attachments.size - 1L) * 2L
    bytes += (attachments.size - 1L) * 2L
    require(chars <= ComposerAttachmentLimits.MaxTotalCharacters && bytes <= ComposerAttachmentLimits.MaxTotalBytes) {
        ComposerAttachmentBudgetError
    }

    val context = attachments.joinToString("\n\n") { item ->
        "<file path=\"${escapeComposerPath(item.attachment.path)}\" name=\"${escapeComposerPath(item.attachment.name)}\">\n" +
            item.content +
            "\n</file>"
    }
    return "请参考以下本地文件内容。\n\n$context\n\n用户请求：\n$draft"
}

private fun escapeComposerPath(value: String): String = value
    .replace("&", "&amp;")
    .replace("\"", "&quot;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
