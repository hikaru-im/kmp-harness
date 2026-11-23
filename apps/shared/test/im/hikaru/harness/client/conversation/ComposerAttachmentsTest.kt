package im.hikaru.harness.client.conversation

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ComposerAttachmentsTest {
    @Test
    fun formatterKeepsRequestAndEscapesFileMetadata() {
        val file = ComposerAttachment("id", "/tmp/a&b.kt", "a< b.kt", 3)
        val result = formatComposerPrompt(
            "请解释",
            listOf(MaterializedComposerAttachment(file, "one\ntwo")),
        )
        assertEquals(
            "请参考以下本地文件内容。\n\n<file path=\"/tmp/a&amp;b.kt\" name=\"a&lt; b.kt\">\none\ntwo\n</file>\n\n用户请求：\n请解释",
            result,
        )
    }

    @Test
    fun formatterLeavesDraftOnlyPromptsOutsideTheAttachmentBudget() {
        val draft = "x".repeat(ComposerAttachmentLimits.MaxTotalCharacters + 1)
        assertEquals(draft, formatComposerPrompt(draft, emptyList()))
    }

    @Test
    fun formatterCountsMixedUtf8DraftAtTheAggregateByteLimit() {
        val file = ComposerAttachment("id", "/tmp/a.txt", "a.txt", 1)
        val attachments = listOf(MaterializedComposerAttachment(file, "x"))
        val tail = "é😀\uD800"
        val available = ComposerAttachmentLimits.MaxTotalBytes.toInt() -
            file.path.length - file.name.length - 1 - 64 - tail.encodeToByteArray().size
        val draft = "中".repeat(available / 3) + "x".repeat(available % 3) + tail

        assertTrue(formatComposerPrompt(draft, attachments).endsWith(draft))
        val error = assertFailsWith<IllegalArgumentException> { formatComposerPrompt(draft + "x", attachments) }
        assertEquals(ComposerAttachmentBudgetError, error.message)
    }

    @Test
    fun materializerAcceptsManyFilesAndRejectsOversizedContent() = runTest {
        val files = (0 until 32).map { index ->
            ComposerAttachment(index.toString(), "/tmp/$index.txt", "$index.txt", 1)
        }
        val materialized = materializeComposerAttachments(files, object : ComposerAttachmentReader {
            override suspend fun read(attachment: ComposerAttachment) = "ok"
        })
        assertEquals(files, materialized.map { it.attachment })
        assertEquals(files.size, materialized.size)

        val large = ComposerAttachment("large", "/tmp/large.txt", "large.txt", 1)
        assertFailsWith<IllegalArgumentException> {
            materializeComposerAttachments(listOf(large), object : ComposerAttachmentReader {
                override suspend fun read(attachment: ComposerAttachment) =
                    "x".repeat(ComposerAttachmentLimits.MaxCharactersPerFile + 1)
            })
        }
    }

    @Test
    fun materializerBoundsAggregatePayloadWithoutLimitingAttachmentCount() = runTest {
        val repeated = (0 until 256).map { index ->
            ComposerAttachment("id-$index", "/tmp/$index", "f", 0)
        }
        val accepted = materializeComposerAttachments(repeated, object : ComposerAttachmentReader {
            override suspend fun read(attachment: ComposerAttachment) = ""
        })
        assertEquals(256, accepted.size)

        val contentOverBudget = (0 until 6).map { index ->
            ComposerAttachment("content-$index", "/tmp/content-$index", "content-$index.txt", 1)
        }
        val contentError = assertFailsWith<IllegalArgumentException> {
            materializeComposerAttachments(contentOverBudget, object : ComposerAttachmentReader {
                override suspend fun read(attachment: ComposerAttachment) =
                    "中".repeat(160_000)
            })
        }
        assertTrue(contentError.message.orEmpty().contains(ComposerAttachmentBudgetError))

        val metadataOverBudget = (0..ComposerAttachmentLimits.MaxTotalCharacters / 64).map { index ->
            ComposerAttachment("meta-$index", "/tmp/$index", "file-$index", 0)
        }
        val metadataError = assertFailsWith<IllegalArgumentException> {
            materializeComposerAttachments(metadataOverBudget, object : ComposerAttachmentReader {
                override suspend fun read(attachment: ComposerAttachment) = ""
            })
        }
        assertTrue(metadataError.message.orEmpty().contains(ComposerAttachmentBudgetError))
    }
}
