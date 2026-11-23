package im.hikaru.ruoyi.framework.excel.core.util

import cn.idev.excel.FastExcelFactory
import cn.idev.excel.annotation.ExcelProperty
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.mock.web.MockMultipartFile
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlin.random.Random

class ExcelUtilsTest {
    class ImportRow {
        @ExcelProperty("Value")
        var value: String = ""
    }

    @Test
    fun `imports an xlsx with a disk backed shared string table`(@TempDir directory: Path) {
        val random = Random(42)
        val rows = List(2_201) {
            ImportRow().apply {
                value = buildString(2_400) { repeat(2_400) { append('a' + random.nextInt(26)) } }
            }
        }
        val workbook = directory.resolve("large-shared-strings.xlsx")
        FastExcelFactory.write(workbook.toFile(), ImportRow::class.java)
            .inMemory(true) // Writes a shared string table instead of inline strings.
            .sheet().doWrite(rows)

        ZipFile(workbook.toFile()).use { zip ->
            // FastExcel switches from MapCache to Ehcache at 5 MB of uncompressed XML.
            assertTrue(zip.getEntry("xl/sharedStrings.xml").size >= 5_000_000)
        }

        val imported = Files.newInputStream(workbook).use { input ->
            val file = MockMultipartFile("file", workbook.fileName.toString(), null, input)
            ExcelUtils.read(file, ImportRow::class.java)
        }
        assertEquals(rows.size, imported.size)
        assertEquals(rows.map { it.value }, imported.map { it.value })
    }
}
