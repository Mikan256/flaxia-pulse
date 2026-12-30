package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.EncodedVector
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.ProfileSourcesResponse
import io.github.mikan256.flaxiapulse.data.api.RecommendationProfile
import java.time.Instant
import java.util.Base64
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

const val RECOMMENDATION_VECTOR_DIM = 768
const val RECOMMENDATION_PROFILE_TTL_MS = 15 * 60 * 1000L
const val MAX_VECTOR_DIM = 4096

/**
 * Decode an int8-quantized embedding (see upstream shared/recommendation/vector-codec.ts).
 * Returns null for malformed, non-finite, empty, or oversized values.
 */
fun decodeEncodedVector(encoded: EncodedVector?, dim: Int? = null): DoubleArray? {
    if (encoded == null) return null
    val scale = encoded.scale
    if (!scale.isFinite() || scale < 0.0) return null
    val data = encoded.data
    if (data.isBlank()) return null
    val bytes = try {
        Base64.getDecoder().decode(data)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (bytes.isEmpty() || bytes.size > MAX_VECTOR_DIM) return null
    if (dim != null && bytes.size != dim) return null
    val vector = DoubleArray(bytes.size)
    for (i in bytes.indices) {
        val unsigned = bytes[i].toInt() and 0xFF
        val signed = if (unsigned > 127) unsigned - 256 else unsigned
        vector[i] = signed * scale
    }
    return vector
}

fun cosineSimilarity(a: DoubleArray, b: DoubleArray): Double {
    val length = min(a.size, b.size)
    if (length == 0) return 0.0
    var dot = 0.0
    var normA = 0.0
    var normB = 0.0
    for (i in 0 until length) {
        val va = if (a[i].isFinite()) a[i] else 0.0
        val vb = if (b[i].isFinite()) b[i] else 0.0
        dot += va * vb
        normA += va * va
        normB += vb * vb
    }
    val denominator = sqrt(normA) * sqrt(normB)
    if (!denominator.isFinite() || denominator == 0.0) return 0.0
    return dot / denominator
}

/** Map cosine [-1, 1] onto [0, 1] so it can be blended with normalized scores. */
fun normalizedCosine(a: DoubleArray, b: DoubleArray): Double =
    ((cosineSimilarity(a, b) + 1.0) / 2.0).coerceIn(0.0, 1.0)

fun normalizeVector(v: DoubleArray): DoubleArray {
    var norm = 0.0
    for (value in v) norm += value * value
    norm = sqrt(norm)
    if (!norm.isFinite() || norm == 0.0) return DoubleArray(v.size)
    return DoubleArray(v.size) { i ->
        val value = v[i]
        if (value.isFinite()) value / norm else 0.0
    }
}

/**
 * Weighted mean of source embeddings, then L2-normalized. Sources with a different dimension,
 * a non-positive/non-finite weight, or non-finite values are ignored rather than corrupting the profile.
 */
fun weightedMeanVector(items: List<Pair<DoubleArray, Double>>, dim: Int): DoubleArray? {
    if (dim !in 1..MAX_VECTOR_DIM) return null
    val accumulator = DoubleArray(dim)
    var totalWeight = 0.0
    for ((vector, weight) in items) {
        if (!weight.isFinite() || weight <= 0.0 || vector.size != dim) continue
        for (i in 0 until dim) {
            val value = vector[i]
            if (value.isFinite()) accumulator[i] += value * weight
        }
        totalWeight += weight
    }
    if (totalWeight <= 0.0 || !totalWeight.isFinite()) return null
    for (i in 0 until dim) accumulator[i] /= totalWeight
    val normalized = normalizeVector(accumulator)
    return if (normalized.any { it != 0.0 }) normalized else null
}

fun isValidRecommendationProfile(profile: RecommendationProfile?): Boolean {
    if (profile == null) return false
    if (profile.v != 1 || profile.model != "weighted-mean-v1") return false
    if (profile.dim !in 1..MAX_VECTOR_DIM) return false
    if (profile.vector.size != profile.dim) return false
    if (!profile.vector.all { it.isFinite() }) return false
    if (profile.sourceCount < 0) return false
    return true
}

fun buildRecommendationProfile(
    response: ProfileSourcesResponse?,
    now: Instant = Instant.now(),
): RecommendationProfile? {
    if (response == null) return null
    val dim = response.dim
    if (dim !in 1..MAX_VECTOR_DIM) return null
    val decoded = ArrayList<Pair<DoubleArray, Double>>()
    for (source in response.sources) {
        val vector = decodeEncodedVector(source.vector, dim) ?: continue
        val weight = source.weight
        if (!weight.isFinite() || weight <= 0.0) continue
        decoded += vector to weight
    }
    val vector = weightedMeanVector(decoded, dim) ?: return null
    return RecommendationProfile(
        v = 1,
        dim = dim,
        vector = normalizeVector(vector).toList(),
        sourceCount = decoded.size,
        sourceVersion = response.sourceVersion,
        builtAt = now.toString(),
        model = "weighted-mean-v1",
    )
}

private class RankedCandidate(
    val item: Post,
    val index: Int,
    val vector: DoubleArray?,
    val base: Double,
    val relevance: Double,
    val combined: Double,
    val author: String,
)

private const val MAX_SIMILARITY_MATRIX_ITEMS = 1024

private val RANK_ORDER = Comparator<RankedCandidate> { a, b ->
    val byCombined = b.combined.compareTo(a.combined)
    if (byCombined != 0) byCombined else a.index.compareTo(b.index)
}

/**
 * Faithful port of upstream src/lib/recommendation/rank.ts: blend relevance with the
 * server's base score, apply MMR diversity and a per-author cap. A null profile preserves
 * the server ordering (clamped combined score) so a locked/absent vault never degrades the feed.
 */
fun rankCandidates(
    items: List<Post>,
    profile: DoubleArray?,
    getVector: (Post) -> DoubleArray?,
    getBaseScore: (Post) -> Double,
    limit: Int,
    personalWeight: Double = 0.45,
    mmrLambda: Double = 0.75,
    maxPerAuthor: Int = 2,
): List<Post> {
    if (limit <= 0 || items.isEmpty()) return emptyList()

    val prepared = items.mapIndexed { index, item ->
        val vector = getVector(item)
        val baseRaw = getBaseScore(item)
        val base = if (baseRaw.isFinite()) baseRaw.coerceIn(0.0, 1.0) else 0.0
        val relevance = if (profile != null && vector != null) normalizedCosine(profile, vector) else 0.0
        val combined = if (profile != null && vector != null) {
            (1.0 - personalWeight) * base + personalWeight * relevance
        } else {
            base
        }
        RankedCandidate(
            item = item,
            index = index,
            vector = vector,
            base = base,
            relevance = relevance,
            combined = combined,
            author = item.userId ?: "",
        )
    }

    if (profile == null) {
        val counts = HashMap<String, Int>()
        val result = ArrayList<Post>()
        val sorted = prepared.sortedWith(RANK_ORDER)
        for (entry in sorted) {
            val author = entry.author
            if (author.isNotEmpty()) {
                val count = counts[author] ?: 0
                if (count >= maxPerAuthor) continue
                counts[author] = count + 1
            }
            result += entry.item
            if (result.size >= limit) break
        }
        return result
    }

    val candidateCount = prepared.size
    val similarities: DoubleArray? = if (candidateCount <= MAX_SIMILARITY_MATRIX_ITEMS) {
        val matrix = DoubleArray(candidateCount * candidateCount)
        for (i in 0 until candidateCount) {
            val left = prepared[i].vector ?: continue
            for (j in i + 1 until candidateCount) {
                val right = prepared[j].vector ?: continue
                val similarity = max(0.0, cosineSimilarity(left, right))
                matrix[i * candidateCount + j] = similarity
                matrix[j * candidateCount + i] = similarity
            }
        }
        matrix
    } else {
        null
    }

    val remaining = prepared.sortedWith(RANK_ORDER).toMutableList()
    val selected = ArrayList<RankedCandidate>()
    val authorCounts = HashMap<String, Int>()

    while (selected.size < limit && remaining.isNotEmpty()) {
        var bestIndex = -1
        var bestScore = Double.NEGATIVE_INFINITY
        for (i in remaining.indices) {
            val candidate = remaining[i]
            if (candidate.author.isNotEmpty() && (authorCounts[candidate.author] ?: 0) >= maxPerAuthor) {
                continue
            }
            var maxSimilarity = 0.0
            if (similarities != null) {
                val rowOffset = candidate.index * candidateCount
                for (picked in selected) {
                    val similarity = similarities[rowOffset + picked.index]
                    if (similarity > maxSimilarity) maxSimilarity = similarity
                }
            } else {
                val candidateVector = candidate.vector
                if (candidateVector != null) {
                    for (picked in selected) {
                        val pickedVector = picked.vector ?: continue
                        val similarity = max(0.0, cosineSimilarity(candidateVector, pickedVector))
                        if (similarity > maxSimilarity) maxSimilarity = similarity
                    }
                }
            }
            val score = mmrLambda * candidate.combined - (1.0 - mmrLambda) * maxSimilarity
            if (score > bestScore) {
                bestScore = score
                bestIndex = i
            }
        }
        if (bestIndex == -1) break
        val chosen = remaining.removeAt(bestIndex)
        selected += chosen
        if (chosen.author.isNotEmpty()) {
            authorCounts[chosen.author] = (authorCounts[chosen.author] ?: 0) + 1
        }
    }

    return selected.map { it.item }
}
