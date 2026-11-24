package im.hikaru.harness.client.settings

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Where a review is presented, not the layout of a diff or whether Git diffs are enabled. */
@Serializable
public enum class GitReviewDelivery {
    @SerialName("inline") Inline,
    @SerialName("separate") Separate,
}

/**
 * Locally remembered preferences. This editor does not apply them to Git or review operations.
 * Harness defaults: no prefix, inline review delivery, and no commit instructions. These are
 * intentional Harness defaults, not values copied from another app or inferred from screenshots.
 */
@Serializable
public data class GitPreferences(
    val branchPrefix: String = "",
    val reviewDelivery: GitReviewDelivery = GitReviewDelivery.Inline,
    val commitInstructions: String = "",
)
