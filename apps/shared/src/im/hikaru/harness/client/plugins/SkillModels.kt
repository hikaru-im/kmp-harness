package im.hikaru.harness.client.plugins

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/**
 * Codex-aligned Skill data structures & management state.
 *
 * Mirrors Codex's `技能` (`Skills`) page (`自定义 → 技能`), Skill Detail modal (`SKILL.md`),
 * and `设置 → 插件 → 技能 N` management tab.
 */
@Serializable
public data class SkillId(val value: String) {
    init {
        require(value.isNotBlank()) { "SkillId must not be blank." }
    }
}

@Serializable
public enum class SkillScope(public val label: String) {
    System("系统"),
    Personal("个人"),
    Project("项目"),
    Plugin("插件"),
}

@Serializable
public data class SkillInterface(
    val displayName: String? = null,
    val shortDescription: String? = null,
    val iconSmall: String? = null,
    val iconLarge: String? = null,
    val brandColorHex: String? = null,
    val defaultPrompt: String? = null,
)

@Serializable
public data class SkillEntry(
    val id: SkillId,
    val name: String,
    val description: String = "",
    val scope: SkillScope = SkillScope.Personal,
    val enabled: Boolean = true,
    val path: String? = null,
    val sourcePluginId: String? = null,
    val ui: SkillInterface? = null,
    val markdownBody: String? = null,
    val removable: Boolean = scope == SkillScope.Personal,
) {
    public val displayTitle: String
        get() = ui?.displayName?.takeIf { it.isNotBlank() } ?: name

    public val summaryDescription: String
        get() = ui?.shortDescription?.takeIf { it.isNotBlank() } ?: description

    public val tryPrompt: String
        get() = ui?.defaultPrompt?.takeIf { it.isNotBlank() } ?: "$$displayTitle "
}

@Serializable
public data class SkillsSnapshot(
    val skills: List<SkillEntry> = emptyList(),
)

public interface SkillsRepository {
    public suspend fun listSkills(): SkillsSnapshot

    public suspend fun setSkillEnabled(id: SkillId, enabled: Boolean): SkillsSnapshot

    public suspend fun removeSkill(id: SkillId): SkillsSnapshot
}

public object UnavailableSkillsRepository : SkillsRepository {
    override suspend fun listSkills(): SkillsSnapshot = SkillsSnapshot(emptyList())

    override suspend fun setSkillEnabled(id: SkillId, enabled: Boolean): SkillsSnapshot {
        throw UnsupportedOperationException("当前环境未接入技能管理后端。")
    }

    override suspend fun removeSkill(id: SkillId): SkillsSnapshot {
        throw UnsupportedOperationException("当前环境未接入技能管理后端。")
    }
}

public data class SkillsState(
    val scope: String = "",
    val loading: Boolean = false,
    val skills: List<SkillEntry> = emptyList(),
    val error: String? = null,
    val searchQuery: String = "",
    val selectedScope: SkillScope? = null,
    val selectedSkillId: SkillId? = null,
    val mutatingSkillId: SkillId? = null,
    val hasSkillsAdapter: Boolean = false,
) {
    public val selectedSkill: SkillEntry?
        get() = selectedSkillId?.let { id -> skills.firstOrNull { it.id == id } }

    public fun filteredSkills(query: String = searchQuery): List<SkillEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return skills
        return skills.filter { skill ->
            skill.displayTitle.contains(trimmed, ignoreCase = true) ||
                skill.name.contains(trimmed, ignoreCase = true) ||
                skill.summaryDescription.contains(trimmed, ignoreCase = true) ||
                skill.scope.label.contains(trimmed, ignoreCase = true)
        }
    }

    public val installedSkills: List<SkillEntry>
        get() = filteredSkills()

    public val availableScopes: List<SkillScope>
        get() = listOf(SkillScope.System, SkillScope.Personal, SkillScope.Project, SkillScope.Plugin)
            .filter { scope -> skills.any { it.scope == scope } }

    public val effectiveBrowseScope: SkillScope?
        get() {
            val scopes = availableScopes
            if (scopes.isEmpty()) return null
            return selectedScope?.takeIf { it in scopes } ?: scopes.first()
        }

    public val scopedSkills: List<SkillEntry>
        get() {
            val target = effectiveBrowseScope ?: return emptyList()
            return filteredSkills().filter { it.scope == target }
        }
}

public class SkillsController(
    private val repository: SkillsRepository? = null,
    initialScope: String = "",
) {
    private val mutableState = MutableStateFlow(
        SkillsState(
            scope = initialScope,
            hasSkillsAdapter = repository != null && repository !is UnavailableSkillsRepository,
        )
    )
    public val state: StateFlow<SkillsState> = mutableState.asStateFlow()

    public suspend fun load() {
        val repo = repository
        if (repo == null || repo is UnavailableSkillsRepository) {
            mutableState.update { it.copy(loading = false, error = null) }
            return
        }
        mutableState.update { it.copy(loading = true, error = null) }
        try {
            val snapshot = repo.listSkills()
            mutableState.update { current ->
                current.copy(
                    loading = false,
                    skills = snapshot.skills,
                    error = null,
                    selectedSkillId = current.selectedSkillId?.takeIf { id -> snapshot.skills.any { it.id == id } },
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            mutableState.update {
                it.copy(
                    loading = false,
                    error = error.message?.takeIf { msg -> msg.isNotBlank() } ?: "读取技能列表失败。",
                )
            }
        }
    }

    public fun setSearchQuery(query: String) {
        mutableState.update { it.copy(searchQuery = query) }
    }

    public fun selectScope(scope: SkillScope) {
        mutableState.update { it.copy(selectedScope = scope) }
    }

    public fun openDetail(id: SkillId) {
        mutableState.update { it.copy(selectedSkillId = id) }
    }

    public fun closeDetail() {
        mutableState.update { it.copy(selectedSkillId = null) }
    }

    public suspend fun setEnabled(id: SkillId, enabled: Boolean) {
        val repo = repository ?: return
        if (repo is UnavailableSkillsRepository) return
        mutableState.update { it.copy(mutatingSkillId = id, error = null) }
        try {
            val snapshot = repo.setSkillEnabled(id, enabled)
            mutableState.update { current ->
                current.copy(
                    skills = snapshot.skills,
                    mutatingSkillId = null,
                    error = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            mutableState.update {
                it.copy(
                    mutatingSkillId = null,
                    error = error.message?.takeIf { msg -> msg.isNotBlank() } ?: "更新技能状态失败。",
                )
            }
        }
    }

    public suspend fun remove(id: SkillId) {
        val repo = repository ?: return
        if (repo is UnavailableSkillsRepository) return
        mutableState.update { it.copy(mutatingSkillId = id, error = null) }
        try {
            val snapshot = repo.removeSkill(id)
            mutableState.update { current ->
                current.copy(
                    skills = snapshot.skills,
                    mutatingSkillId = null,
                    selectedSkillId = current.selectedSkillId?.takeIf { sel -> sel != id && snapshot.skills.any { it.id == sel } },
                    error = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            mutableState.update {
                it.copy(
                    mutatingSkillId = null,
                    error = error.message?.takeIf { msg -> msg.isNotBlank() } ?: "卸载技能失败。",
                )
            }
        }
    }
}
