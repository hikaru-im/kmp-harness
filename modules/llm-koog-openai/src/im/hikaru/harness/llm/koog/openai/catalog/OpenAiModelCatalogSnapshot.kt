package im.hikaru.harness.llm.koog.openai.catalog

import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import im.hikaru.harness.llm.LlmModelReasoningInfo
import im.hikaru.harness.llm.LlmReasoningEffortInfo
import im.hikaru.harness.llm.ModelModality
import im.hikaru.harness.llm.ReasoningEffortId
import im.hikaru.harness.llm.koog.KoogModelRoute
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull

/** Nullable, source-shaped models.dev facts; missing and JSON null both remain unknown. */
internal data class OpenAiModelsDevMetadata(
    val reasoning: Boolean? = null,
    val toolCall: Boolean? = null,
    val structuredOutput: Boolean? = null,
    val temperature: Boolean? = null,
    val modalities: OpenAiModelsDevModalities? = null,
    val cost: OpenAiModelsDevCost? = null,
    val limit: OpenAiModelsDevLimit? = null,
)

internal data class OpenAiModelsDevModalities(
    val input: List<String>? = null,
    val output: List<String>? = null,
)

/** Cost values retain their original JSON number representation in addition to the raw route metadata. */
internal data class OpenAiModelsDevCost(
    val input: JsonElement? = null,
    val output: JsonElement? = null,
    val cacheRead: JsonElement? = null,
    val cacheWrite: JsonElement? = null,
)

internal data class OpenAiModelsDevLimit(
    val context: Long? = null,
    val input: Long? = null,
    val output: Long? = null,
)

internal data class OpenAiSnapshotModel(
    val id: String,
    val name: String,
    val description: String,
    val contextWindow: Long? = null,
    val maxOutputTokens: Long? = null,
    val inputModalities: List<ModelModality>? = null,
    val reasoning: Boolean? = null,
    val reasoningEfforts: List<String> = emptyList(),
    val toolCall: Boolean? = null,
    val structuredOutput: Boolean? = null,
    val temperature: Boolean? = null,
    val modelDev: OpenAiModelsDevMetadata = OpenAiModelsDevMetadata(),
    /** Exact models.dev-shaped values used by route/model consumers. */
    val metadata: JsonObject = JsonObject(emptyMap()),
) {
    fun toRoute(endpoint: LLMCapability): KoogModelRoute {
        val capabilities = mutableListOf(LLMCapability.Completion, endpoint)
        if (temperature == true) capabilities += LLMCapability.Temperature
        if (reasoning == true) capabilities += LLMCapability.Thinking
        if (ModelModality.IMAGE in inputModalities.orEmpty()) capabilities += LLMCapability.Vision.Image
        val model = LLModel(
            provider = LLMProvider.OpenAI,
            id = id,
            contextLength = contextWindow,
            maxOutputTokens = maxOutputTokens,
            capabilities = capabilities,
        )
        val reasoningInfo = reasoning?.takeIf { it }?.let {
            LlmModelReasoningInfo(
                reasoningEfforts.map { effort ->
                    LlmReasoningEffortInfo(ReasoningEffortId(effort), effort)
                }
            )
        }
        return KoogModelRoute(
            model = model,
            name = name,
            description = description,
            inputModalities = inputModalities,
            reasoning = reasoningInfo,
            metadata = metadata,
        )
    }
}

/** Bundled, offline snapshot generated from models.dev. Revision is recorded for reviewability. */
internal object OpenAiModelCatalogSnapshot {
    const val SOURCE_REVISION = "26703fa74cc2a990d4a095d5dce6d79dd2202524"
    val models: List<OpenAiSnapshotModel> by lazy {
        val stream =
            OpenAiModelCatalogSnapshot::class.java.getResourceAsStream("/model-catalog/openai.json")
                ?: error("Bundled OpenAI models.dev snapshot is missing")
        decodeOpenAiModelCatalogSnapshot(stream.bufferedReader().use { it.readText() })
    }
}

internal fun decodeOpenAiModelCatalogSnapshot(content: String): List<OpenAiSnapshotModel> {
    val root = Json.parseToJsonElement(content).requireObject("root")
    require(root.keys == setOf("schemaVersion", "source", "models")) {
        "OpenAI model snapshot root has invalid fields"
    }
    require(root.requiredLong("schemaVersion") == 1L) {
        "Unsupported OpenAI model snapshot schema"
    }
    val source = root.getValue("source").requireObject("source")
    require(source.keys == setOf("repository", "revision", "license", "notice")) {
        "OpenAI model snapshot source has invalid fields"
    }
    require(source.requiredString("repository") == "https://github.com/anomalyco/models.dev") {
        "OpenAI model snapshot repository is invalid"
    }
    require(source.requiredString("revision") == OpenAiModelCatalogSnapshot.SOURCE_REVISION) {
        "OpenAI model snapshot revision is invalid"
    }
    require(source.requiredString("license") == "MIT") {
        "OpenAI model snapshot license is invalid"
    }
    require(source.requiredString("notice").isNotBlank()) {
        "OpenAI model snapshot notice must not be blank"
    }
    val parsed = root.getValue("models").requireArray("models").mapIndexed { index, element ->
        parseOpenAiSnapshotModel(element.requireObject("models[$index]"), index)
    }
    require(parsed.map(OpenAiSnapshotModel::id).distinct().size == parsed.size) {
        "OpenAI model snapshot contains duplicate ids"
    }
    return parsed
}

private fun parseOpenAiSnapshotModel(value: JsonObject, index: Int): OpenAiSnapshotModel {
    val allowed =
        setOf(
            "id", "name", "description", "contextWindow", "maxOutputTokens", "inputModalities",
            "reasoning", "reasoningEfforts", "toolCall", "structuredOutput", "temperature",
            "tool_call", "structured_output", "modalities", "cost", "limit", "reasoning_options",
            "metadata",
        )
    require(value.keys.all(allowed::contains)) {
        "OpenAI model snapshot entry $index has invalid fields"
    }
    val id = value.requiredString("id")
    val name = value.requiredString("name")
    val description = value.requiredString("description")
    require(id.isNotBlank() && name.isNotBlank() && description.isNotBlank()) {
        "OpenAI model snapshot entry $index has blank text fields"
    }

    val sourceModalities =
        if ("modalities" in value) parseModelsDevModalities(value.getValue("modalities"), index)
        else null
    val legacyModalities = value["inputModalities"]?.let { element ->
        element.optionalStringList("inputModalities", index).also { modalities ->
            require(modalities == null || modalities.distinct().size == modalities.size) {
                "OpenAI model snapshot entry $index has duplicate input modalities"
            }
        }
    }
    val rawInputModalities =
        if ("modalities" in value) sourceModalities?.input
        else legacyModalities
    val inputModalities = rawInputModalities?.mapNotNull { modality ->
        when (modality) {
            "text" -> ModelModality.TEXT
            "image" -> ModelModality.IMAGE
            else -> null
        }
    }

    val sourceLimit =
        if ("limit" in value) parseModelsDevLimit(value.getValue("limit"), index)
        else null
    val contextWindow =
        if (sourceLimit != null || "limit" in value) sourceLimit?.context
        else value["contextWindow"]?.optionalLong("contextWindow")
    val maxOutputTokens =
        if (sourceLimit != null || "limit" in value) sourceLimit?.output
        else value["maxOutputTokens"]?.optionalLong("maxOutputTokens")
    require(contextWindow == null || contextWindow > 0L) {
        "OpenAI model snapshot entry $index has non-positive context limit"
    }
    require(maxOutputTokens == null || maxOutputTokens > 0L) {
        "OpenAI model snapshot entry $index has non-positive output limit"
    }

    val reasoning = value.optionalBoolean("reasoning")
    val toolCall = value.optionalBooleanPrefer("tool_call", "toolCall")
    val structuredOutput = value.optionalBooleanPrefer("structured_output", "structuredOutput")
    val temperature = value.optionalBoolean("temperature")
    val efforts = parseReasoningEfforts(value, index)
    require(efforts.distinct().size == efforts.size && (reasoning != false || efforts.isEmpty())) {
        "OpenAI model snapshot entry $index has invalid reasoning efforts"
    }

    val cost =
        if ("cost" in value) parseModelsDevCost(value.getValue("cost"), index)
        else null
    val rawMetadata = value.modelsDevMetadata()
    return OpenAiSnapshotModel(
        id = id,
        name = name,
        description = description,
        contextWindow = contextWindow,
        maxOutputTokens = maxOutputTokens,
        inputModalities = inputModalities,
        reasoning = reasoning,
        reasoningEfforts = efforts,
        toolCall = toolCall,
        structuredOutput = structuredOutput,
        temperature = temperature,
        modelDev = OpenAiModelsDevMetadata(
            reasoning = reasoning,
            toolCall = toolCall,
            structuredOutput = structuredOutput,
            temperature = temperature,
            modalities = sourceModalities,
            cost = cost,
            limit = sourceLimit,
        ),
        metadata = rawMetadata,
    )
}

private fun parseModelsDevModalities(element: JsonElement, index: Int): OpenAiModelsDevModalities? {
    if (element == JsonNull) return null
    val value = element.requireObject("models[$index].modalities")
    require(value.keys.all { it == "input" || it == "output" }) {
        "OpenAI model snapshot entry $index has invalid modalities fields"
    }
    val input = value["input"]?.optionalStringList("modalities.input", index)
    val output = value["output"]?.optionalStringList("modalities.output", index)
    require(input == null || input.distinct().size == input.size) {
        "OpenAI model snapshot entry $index has duplicate input modalities"
    }
    require(output == null || output.distinct().size == output.size) {
        "OpenAI model snapshot entry $index has duplicate output modalities"
    }
    return OpenAiModelsDevModalities(
        input = input,
        output = output,
    )
}

private fun parseModelsDevCost(element: JsonElement, index: Int): OpenAiModelsDevCost? {
    if (element == JsonNull) return null
    val value = element.requireObject("models[$index].cost")
    return OpenAiModelsDevCost(
        input = value["input"]?.optionalNumber("cost.input"),
        output = value["output"]?.optionalNumber("cost.output"),
        cacheRead = value["cache_read"]?.optionalNumber("cost.cache_read"),
        cacheWrite = value["cache_write"]?.optionalNumber("cost.cache_write"),
    )
}

private fun parseModelsDevLimit(element: JsonElement, index: Int): OpenAiModelsDevLimit? {
    if (element == JsonNull) return null
    val value = element.requireObject("models[$index].limit")
    return OpenAiModelsDevLimit(
        context = value["context"]?.optionalLong("limit.context"),
        input = value["input"]?.optionalLong("limit.input"),
        output = value["output"]?.optionalLong("limit.output"),
    )
}

private fun parseReasoningEfforts(value: JsonObject, index: Int): List<String> {
    if ("reasoning_options" in value) {
        val options = value.getValue("reasoning_options")
        if (options == JsonNull) return emptyList()
        return options.requireArray("reasoning_options").flatMap { option ->
            val optionObject = option.requireObject("reasoning option")
            if (optionObject["type"]?.let { (it as? JsonPrimitive)?.content } != "effort") {
                emptyList()
            } else {
                optionObject["values"]?.optionalStringList("reasoning_options.values", index).orEmpty()
            }
        }.also { efforts ->
            require(efforts.all(String::isNotBlank)) {
                "OpenAI model snapshot entry $index has a blank reasoning effort"
            }
        }
    }
    return value["reasoningEfforts"]?.optionalStringList("reasoningEfforts", index).orEmpty()
}

private fun JsonObject.modelsDevMetadata(): JsonObject =
    buildJsonObject {
        val supplied = this@modelsDevMetadata["metadata"] as? JsonObject
        supplied?.forEach { (key, element) -> put(key, element) }
        for (key in listOf("reasoning", "temperature", "modalities", "cost", "limit", "reasoning_options")) {
            if (key in this@modelsDevMetadata) put(key, this@modelsDevMetadata.getValue(key))
        }
        if ("tool_call" in this@modelsDevMetadata) {
            put("tool_call", this@modelsDevMetadata.getValue("tool_call"))
        } else if ("toolCall" in this@modelsDevMetadata) {
            put("tool_call", this@modelsDevMetadata.getValue("toolCall"))
        }
        if ("structured_output" in this@modelsDevMetadata) {
            put("structured_output", this@modelsDevMetadata.getValue("structured_output"))
        } else if ("structuredOutput" in this@modelsDevMetadata) {
            put("structured_output", this@modelsDevMetadata.getValue("structuredOutput"))
        }
    }

private fun JsonObject.optionalBoolean(name: String): Boolean? =
    get(name)?.optionalBoolean(name)

private fun JsonObject.optionalBooleanPrefer(primary: String, legacy: String): Boolean? =
    if (primary in this) getValue(primary).optionalBoolean(primary) else get(legacy)?.optionalBoolean(legacy)

private fun JsonElement.optionalBoolean(label: String): Boolean? {
    if (this == JsonNull) return null
    val primitive = this as? JsonPrimitive
    require(primitive != null && !primitive.isString && primitive.booleanOrNull != null) {
        "OpenAI model snapshot $label must be a boolean or null"
    }
    return primitive.booleanOrNull
}

private fun JsonElement.optionalLong(label: String): Long? {
    if (this == JsonNull) return null
    val primitive = this as? JsonPrimitive
    require(primitive != null && !primitive.isString && primitive.longOrNull != null) {
        "OpenAI model snapshot $label must be an integer or null"
    }
    return primitive.longOrNull
}

private fun JsonElement.optionalNumber(label: String): JsonElement? {
    if (this == JsonNull) return null
    val primitive = this as? JsonPrimitive
    require(primitive != null && !primitive.isString && primitive.content.toDoubleOrNull() != null) {
        "OpenAI model snapshot $label must be a number or null"
    }
    return this
}

private fun JsonElement.requireObject(label: String): JsonObject =
    this as? JsonObject
        ?: throw IllegalArgumentException("OpenAI model snapshot $label must be an object")

private fun JsonElement.requireArray(label: String): JsonArray =
    this as? JsonArray
        ?: throw IllegalArgumentException("OpenAI model snapshot $label must be an array")

private fun JsonElement.requireString(label: String): String {
    val primitive = this as? JsonPrimitive
    require(primitive != null && primitive.isString) {
        "OpenAI model snapshot $label must be a string"
    }
    return primitive.content
}

private fun JsonElement.requireStringList(label: String, index: Int): List<String> {
    require(this != JsonNull) {
        "OpenAI model snapshot $label must be an array"
    }
    return requireArray("$label at model $index").map { it.requireString(label) }
}

private fun JsonElement.optionalStringList(label: String, index: Int): List<String>? =
    if (this == JsonNull) null else requireStringList(label, index)

private fun JsonObject.requiredString(name: String): String =
    getValue(name).requireString(name)

private fun JsonObject.requiredLong(name: String): Long {
    val primitive = getValue(name) as? JsonPrimitive
    require(primitive != null && !primitive.isString && primitive.longOrNull != null) {
        "OpenAI model snapshot $name must be an integer"
    }
    return checkNotNull(primitive.longOrNull)
}
