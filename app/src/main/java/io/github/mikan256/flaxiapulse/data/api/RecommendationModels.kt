package io.github.mikan256.flaxiapulse.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EncodedVector(
    val scale: Double = 0.0,
    val data: String = "",
)

@Serializable
data class VectorMeta(
    val dim: Int? = null,
    val encoding: String? = null,
)

@Serializable
data class RecommendedPostsResponse(
    val posts: List<Post> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
    val vectors: Map<String, EncodedVector> = emptyMap(),
    @SerialName("vector_meta") val vectorMeta: VectorMeta? = null,
    @SerialName("base_scores") val baseScores: Map<String, Double> = emptyMap(),
)

@Serializable
data class RecommendationProfile(
    val v: Int = 1,
    val dim: Int = 0,
    val vector: List<Double> = emptyList(),
    val sourceCount: Int = 0,
    val sourceVersion: String = "",
    val builtAt: String = "",
    val model: String = "weighted-mean-v1",
)

@Serializable
data class ProfileSource(
    @SerialName("post_id") val postId: String = "",
    val kind: String = "",
    val weight: Double = 0.0,
    @SerialName("created_at") val createdAt: String? = null,
    val vector: EncodedVector? = null,
)

@Serializable
data class ProfileSourcesResponse(
    val v: Int = 1,
    val dim: Int = 0,
    val encoding: String? = null,
    val sources: List<ProfileSource> = emptyList(),
    @SerialName("source_version") val sourceVersion: String = "",
)
