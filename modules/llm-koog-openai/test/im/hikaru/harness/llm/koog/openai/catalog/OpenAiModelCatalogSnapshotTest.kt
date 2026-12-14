package im.hikaru.harness.llm.koog.openai.catalog

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class OpenAiModelCatalogSnapshotTest {
    @Test
    fun bundledSnapshotShouldDecodeAllPinnedModels() {
        assertEquals(29, OpenAiModelCatalogSnapshot.models.size)
    }

    @Test
    fun sourceShapedMetadataShouldRoundTripIntoTypedAndRawRouteFacts() {
        val model = decodeOpenAiModelCatalogSnapshot(validSnapshot).single()

        assertEquals(true, model.modelDev.reasoning)
        assertEquals(true, model.modelDev.toolCall)
        assertEquals(false, model.modelDev.structuredOutput)
        assertEquals(true, model.modelDev.temperature)
        assertEquals(listOf("text", "image", "pdf"), model.modelDev.modalities?.input)
        assertEquals(listOf("text"), model.modelDev.modalities?.output)
        assertEquals("0.4", model.modelDev.cost?.input?.jsonPrimitive?.content)
        assertEquals("1.6", model.modelDev.cost?.output?.jsonPrimitive?.content)
        assertEquals(128L, model.modelDev.limit?.context)
        assertEquals(32L, model.modelDev.limit?.output)
        assertEquals("pdf", model.metadata["modalities"]!!.jsonObject["input"]!!.jsonArray[2].jsonPrimitive.content)
        assertEquals("0.4", model.metadata["cost"]!!.jsonObject["input"]!!.jsonPrimitive.content)
    }

    @Test
    fun missingAndNullSourceFieldsRemainUnknown() {
        val unknownSnapshot =
            validSnapshot
                .replace("\"reasoning\": true,\n", "")
                .replace("\"tool_call\": true,\n", "")
                .replace("\"temperature\": true,\n", "")
                .replace("\"structured_output\": false,\n", "\"structured_output\": null,\n")
                .replace("\"input\": [\"text\", \"image\", \"pdf\"]", "\"input\": null")
                .replace("\"context\": 128", "\"context\": null")

        val model = decodeOpenAiModelCatalogSnapshot(unknownSnapshot).single()

        assertNull(model.modelDev.reasoning)
        assertNull(model.modelDev.toolCall)
        assertNull(model.modelDev.temperature)
        assertNull(model.modelDev.modalities?.input)
        assertNull(model.modelDev.limit?.context)
        assertNull(model.metadata["reasoning"])
        assertEquals("null", model.metadata["structured_output"].toString())
    }

    @Test
    fun decoderShouldRejectInvalidTypesLimitsAndDuplicateCapabilities() {
        val invalidSnapshots =
            listOf(
                validSnapshot.replace("\"schemaVersion\": 1", "\"schemaVersion\": \"1\""),
                validSnapshot.replace("\"id\": \"model\"", "\"id\": 1"),
                validSnapshot.replace("\"context\": 128", "\"context\": 0"),
                validSnapshot.replace("[\"text\", \"image\", \"pdf\"]", "[\"text\", \"text\", \"pdf\"]"),
                validSnapshot.replace("[\"low\", \"high\"]", "[\"low\", \"low\"]"),
                validSnapshot.replace("\"tool_call\": true", "\"tool_call\": \"true\""),
                validSnapshot.replace("\"input\": 0.4", "\"input\": \"0.4\""),
                validSnapshot.replace("\"output\": 32", "\"output\": \"32\""),
            )

        invalidSnapshots.forEach { content ->
            assertFailsWith<IllegalArgumentException> {
                decodeOpenAiModelCatalogSnapshot(content)
            }
        }
    }

    private val validSnapshot =
        """
        {
          "schemaVersion": 1,
          "source": {
            "repository": "https://github.com/anomalyco/models.dev",
            "revision": "26703fa74cc2a990d4a095d5dce6d79dd2202524",
            "license": "MIT",
            "notice": "Generated from models.dev; see repository license."
          },
          "models": [
            {
              "id": "model",
              "name": "Model",
              "description": "Source-shaped fixture",
              "reasoning": true,
              "tool_call": true,
              "structured_output": false,
              "temperature": true,
              "reasoning_options": [{"type": "effort", "values": ["low", "high"]}],
              "modalities": {"input": ["text", "image", "pdf"], "output": ["text"]},
              "cost": {"input": 0.4, "output": 1.6, "cache_read": 0.1, "cache_write": 0.2},
              "limit": {"context": 128, "input": 96, "output": 32}
            }
          ]
        }
        """.trimIndent()
}
