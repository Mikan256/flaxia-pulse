package io.github.mikan256.flaxiapulse.util

import io.github.mikan256.flaxiapulse.data.api.EncodedVector
import io.github.mikan256.flaxiapulse.data.api.Post
import io.github.mikan256.flaxiapulse.data.api.ProfileSource
import io.github.mikan256.flaxiapulse.data.api.ProfileSourcesResponse
import io.github.mikan256.flaxiapulse.data.api.RecommendationProfile
import java.time.Instant
import java.util.Base64
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationMathTest {
    @Test
    fun decodeEncodedVectorDecodesSignedInt8AndValidatesShape() {
        val bytes = byteArrayOf(-1, 0, 1, 127, -128)
        val encoded = EncodedVector(scale = 0.5, data = base64(bytes))
        val decoded = decodeEncodedVector(encoded, dim = 5)
        assertNotNull(decoded)
        assertArrayEquals(
            doubleArrayOf(-0.5, 0.0, 0.5, 63.5, -64.0),
            decoded ?: throw AssertionError(),
            0.0,
        )

        val zero = decodeEncodedVector(EncodedVector(scale = 0.0, data = base64(byteArrayOf(127, -128))))
        assertArrayEquals(doubleArrayOf(0.0, 0.0), zero ?: throw AssertionError(), 0.0)

        assertNull(decodeEncodedVector(null))
        assertNull(decodeEncodedVector(EncodedVector(scale = -0.1, data = base64(byteArrayOf(1)))))
        assertNull(decodeEncodedVector(EncodedVector(scale = Double.NaN, data = base64(byteArrayOf(1)))))
        assertNull(decodeEncodedVector(EncodedVector(scale = Double.POSITIVE_INFINITY, data = base64(byteArrayOf(1)))))
        for (badData in listOf("", "   ", "!!!", "a", "not base64!")) {
            assertNull(badData, decodeEncodedVector(EncodedVector(scale = 0.5, data = badData)))
        }
        assertNull(decodeEncodedVector(encoded, dim = 4))
        assertNull(decodeEncodedVector(encoded, dim = 6))
        assertNull(
            decodeEncodedVector(
                EncodedVector(scale = 0.5, data = base64(ByteArray(MAX_VECTOR_DIM + 1))),
            ),
        )
        assertNotNull(
            decodeEncodedVector(
                EncodedVector(scale = 0.5, data = base64(ByteArray(MAX_VECTOR_DIM))),
            ),
        )
    }

    @Test
    fun cosineNormalizedCosineAndNormalizeVectorMatchReference() {
        assertEquals(1.0, cosineSimilarity(doubleArrayOf(1.0, 0.0), doubleArrayOf(1.0, 0.0)), 1e-12)
        assertEquals(-1.0, cosineSimilarity(doubleArrayOf(1.0, 0.0), doubleArrayOf(-1.0, 0.0)), 1e-12)
        assertEquals(0.0, cosineSimilarity(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1.0)), 1e-12)
        assertEquals(0.0, cosineSimilarity(doubleArrayOf(0.0, 0.0), doubleArrayOf(1.0, 0.0)), 0.0)
        assertEquals(0.0, cosineSimilarity(doubleArrayOf(), doubleArrayOf(1.0)), 0.0)
        // Only the common prefix participates, mirroring the upstream length=min(a,b) loop.
        assertEquals(1.0, cosineSimilarity(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(1.0, 2.0)), 1e-12)

        assertEquals(1.0, normalizedCosine(doubleArrayOf(1.0, 0.0), doubleArrayOf(1.0, 0.0)), 1e-12)
        assertEquals(0.0, normalizedCosine(doubleArrayOf(1.0, 0.0), doubleArrayOf(-1.0, 0.0)), 1e-12)
        assertEquals(0.5, normalizedCosine(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1.0)), 1e-12)

        assertArrayEquals(
            doubleArrayOf(0.6, 0.8),
            normalizeVector(doubleArrayOf(3.0, 4.0)),
            1e-12,
        )
        assertArrayEquals(doubleArrayOf(0.0, 0.0), normalizeVector(doubleArrayOf(0.0, 0.0)), 0.0)
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 0.0), normalizeVector(doubleArrayOf(1.0, Double.NaN, 2.0)), 0.0)
        assertArrayEquals(
            doubleArrayOf(0.0, 0.0),
            normalizeVector(doubleArrayOf(Double.POSITIVE_INFINITY, 1.0)),
            0.0,
        )
    }

    @Test
    fun weightedMeanVectorSkipsInvalidSourcesAndNormalizes() {
        val mean = weightedMeanVector(
            listOf(
                doubleArrayOf(1.0, 0.0) to 3.0,
                doubleArrayOf(0.0, 1.0) to 1.0,
            ),
            dim = 2,
        )
        assertNotNull(mean)
        assertArrayEquals(
            doubleArrayOf(0.75 / sqrt(0.625), 0.25 / sqrt(0.625)),
            mean ?: throw AssertionError(),
            1e-12,
        )

        val filtered = weightedMeanVector(
            listOf(
                doubleArrayOf(1.0, 0.0) to 0.0,
                doubleArrayOf(1.0, 0.0) to -2.0,
                doubleArrayOf(1.0, 0.0) to Double.NaN,
                doubleArrayOf(1.0, 0.0) to Double.POSITIVE_INFINITY,
                doubleArrayOf(1.0, 0.0, 0.0) to 1.0,
                doubleArrayOf(0.0, 1.0) to 2.0,
            ),
            dim = 2,
        )
        assertNotNull(filtered)
        assertArrayEquals(doubleArrayOf(0.0, 1.0), filtered ?: throw AssertionError(), 1e-12)

        assertNull(weightedMeanVector(emptyList(), dim = 2))
        assertNull(weightedMeanVector(listOf(doubleArrayOf(1.0, 0.0) to 0.0), dim = 2))
        assertNull(weightedMeanVector(listOf(doubleArrayOf(1.0, 0.0) to 1.0), dim = 0))
        assertNull(weightedMeanVector(listOf(doubleArrayOf(1.0, 0.0) to 1.0), dim = -1))
        assertNull(weightedMeanVector(listOf(doubleArrayOf(1.0, 0.0) to 1.0), dim = MAX_VECTOR_DIM + 1))
        assertNull(weightedMeanVector(listOf(doubleArrayOf(0.0, 0.0) to 1.0), dim = 2))
    }

    @Test
    fun validatesRecommendationProfileShape() {
        val valid = RecommendationProfile(
            v = 1,
            dim = 2,
            vector = listOf(0.6, 0.8),
            sourceCount = 3,
            sourceVersion = "v1",
            builtAt = "2026-01-01T00:00:00Z",
            model = "weighted-mean-v1",
        )
        assertTrue(isValidRecommendationProfile(valid))
        // Shape validation mirrors upstream: builtAt is only required to be a string.
        assertTrue(isValidRecommendationProfile(valid.copy(builtAt = "not-a-date")))
        assertFalse(isValidRecommendationProfile(null))
        assertFalse(isValidRecommendationProfile(valid.copy(v = 2)))
        assertFalse(isValidRecommendationProfile(valid.copy(model = "other")))
        assertFalse(isValidRecommendationProfile(valid.copy(dim = 0, vector = emptyList())))
        assertFalse(isValidRecommendationProfile(valid.copy(dim = MAX_VECTOR_DIM + 1)))
        assertFalse(isValidRecommendationProfile(valid.copy(dim = 3)))
        assertFalse(isValidRecommendationProfile(valid.copy(vector = listOf(0.6, Double.NaN))))
        assertFalse(isValidRecommendationProfile(valid.copy(vector = listOf(0.6, Double.POSITIVE_INFINITY))))
        assertFalse(isValidRecommendationProfile(valid.copy(sourceCount = -1)))
    }

    @Test
    fun buildsNormalizedWeightedMeanRecommendationProfile() {
        val now = Instant.parse("2026-01-02T03:04:05Z")
        val response = ProfileSourcesResponse(
            v = 1,
            dim = 2,
            encoding = "int8",
            sources = listOf(
                ProfileSource(
                    postId = "p1",
                    kind = "fresh",
                    weight = 3.0,
                    createdAt = "2026-01-01T00:00:00Z",
                    vector = int8Vector(2, 1.0 / 127.0, 127, 0),
                ),
                ProfileSource(
                    postId = "p2",
                    kind = "bookmark",
                    weight = 1.0,
                    vector = int8Vector(2, 1.0 / 127.0, 0, 127),
                ),
                ProfileSource(
                    postId = "p3",
                    kind = "view",
                    weight = 0.0,
                    vector = int8Vector(2, 1.0 / 127.0, 127, 0),
                ),
                ProfileSource(
                    postId = "p4",
                    kind = "view",
                    weight = -1.0,
                    vector = int8Vector(2, 1.0 / 127.0, 127, 0),
                ),
                ProfileSource(postId = "p5", kind = "view", weight = 1.0, vector = null),
                ProfileSource(
                    postId = "p6",
                    kind = "view",
                    weight = 1.0,
                    vector = int8Vector(3, 1.0 / 127.0, 127, 0, 0),
                ),
            ),
            sourceVersion = "sv-1",
        )
        val profile = buildRecommendationProfile(response, now = now)
        assertNotNull(profile)
        val built = profile ?: throw AssertionError()
        assertEquals(1, built.v)
        assertEquals(2, built.dim)
        assertEquals(2, built.sourceCount)
        assertEquals("sv-1", built.sourceVersion)
        assertEquals(now.toString(), built.builtAt)
        assertEquals("weighted-mean-v1", built.model)
        assertEquals(0.75 / sqrt(0.625), built.vector[0], 1e-9)
        assertEquals(0.25 / sqrt(0.625), built.vector[1], 1e-9)
        assertTrue(isValidRecommendationProfile(built))

        assertNull(buildRecommendationProfile(null, now = now))
        assertNull(buildRecommendationProfile(response.copy(dim = 0), now = now))
        assertNull(buildRecommendationProfile(response.copy(dim = MAX_VECTOR_DIM + 1), now = now))
        assertNull(buildRecommendationProfile(response.copy(sources = emptyList()), now = now))
        assertNull(
            buildRecommendationProfile(
                response.copy(
                    sources = listOf(
                        ProfileSource(postId = "p1", weight = 1.0, vector = null),
                        ProfileSource(
                            postId = "p2",
                            weight = 0.0,
                            vector = int8Vector(2, 1.0 / 127.0, 127, 0),
                        ),
                    ),
                ),
                now = now,
            ),
        )
    }

    @Test
    fun rankWithoutProfileSortsByClampedBaseScoreWithAuthorCap() {
        val items = listOf(
            post("b", "a"),
            post("a", "a"),
            post("c", "a"),
            post("d", "a"),
            post("e", "b"),
        )
        val bases = mapOf("a" to 1.0, "b" to 1.0, "c" to 0.8, "d" to 0.7, "e" to 0.2)
        val ranked = rankCandidates(
            items = items,
            profile = null,
            getVector = { null },
            getBaseScore = { bases.getValue(it.id) },
            limit = 4,
        )
        // Ties preserve original index order (b before a); author "a" is capped at 2.
        assertEquals(listOf("b", "a", "e"), ranked.map { it.id })

        val capped = rankCandidates(
            items = items.filter { it.userId == "a" },
            profile = null,
            getVector = { null },
            getBaseScore = { bases.getValue(it.id) },
            limit = 10,
        )
        assertEquals(listOf("b", "a"), capped.map { it.id })

        val clamped = listOf(
            post("low", "x"),
            post("over", "y"),
            post("nan", "z"),
            post("neg", "w"),
        )
        val clampScores = mapOf(
            "low" to 1.0,
            "over" to 5.0,
            "nan" to Double.NaN,
            "neg" to -3.0,
        )
        val clampedRanked = rankCandidates(
            items = clamped,
            profile = null,
            getVector = { null },
            getBaseScore = { clampScores.getValue(it.id) },
            limit = 10,
        )
        // over clamps to 1.0 and ties with low (earlier index low first); nan/neg clamp to 0.
        assertEquals(listOf("low", "over", "nan", "neg"), clampedRanked.map { it.id })

        val blankAuthors = listOf(
            post("n1", null),
            post("n2", ""),
            post("n3", null),
        )
        val blankRanked = rankCandidates(
            items = blankAuthors,
            profile = null,
            getVector = { null },
            getBaseScore = { 1.0 },
            limit = 10,
        )
        assertEquals(listOf("n1", "n2", "n3"), blankRanked.map { it.id })

        assertEquals(emptyList<Post>(), rankCandidates(items, null, { null }, { 1.0 }, limit = 0))
        assertEquals(emptyList<Post>(), rankCandidates(items, null, { null }, { 1.0 }, limit = -2))
        assertEquals(emptyList<Post>(), rankCandidates(emptyList(), null, { null }, { 1.0 }, limit = 5))
    }

    @Test
    fun rankWithProfileBlendsRelevanceAndFallsBackToBaseWhenVectorMissing() {
        val profile = doubleArrayOf(1.0, 0.0)
        val items = listOf(
            post("weak", "a"),
            post("strong", "b"),
            post("nov", "c"),
        )
        val vectors = mapOf(
            "weak" to doubleArrayOf(-1.0, 0.0),
            "strong" to doubleArrayOf(1.0, 0.0),
            "nov" to null,
        )
        val bases = mapOf("weak" to 0.9, "strong" to 0.2, "nov" to 0.8)
        val ranked = rankCandidates(
            items = items,
            profile = profile,
            getVector = { vectors[it.id] },
            getBaseScore = { bases.getValue(it.id) },
            limit = 10,
            mmrLambda = 1.0,
        )
        // nov (no vector) keeps base 0.8; strong = 0.55*0.2 + 0.45*1 = 0.56; weak = 0.55*0.9 + 0 = 0.495.
        assertEquals(listOf("nov", "strong", "weak"), ranked.map { it.id })

        val missingOnly = rankCandidates(
            items = listOf(post("nov", "c")),
            profile = profile,
            getVector = { null },
            getBaseScore = { 0.3 },
            limit = 5,
            mmrLambda = 1.0,
        )
        assertEquals(listOf("nov"), missingOnly.map { it.id })
    }

    @Test
    fun rankWithProfileAppliesMmrDiversityAndLambdaEffect() {
        val profile = doubleArrayOf(1.0, 0.0)
        val items = listOf(
            post("x1", "a"),
            post("x2", "b"),
            post("y", "c"),
        )
        val vectors = mapOf(
            "x1" to doubleArrayOf(1.0, 0.0),
            "x2" to doubleArrayOf(1.0, 0.0),
            "y" to doubleArrayOf(0.0, 1.0),
        )
        val bases = mapOf("x1" to 0.8, "x2" to 0.6, "y" to 0.6)
        val args = Triple(items, profile, vectors)
        val diverse = rankCandidates(
            items = args.first,
            profile = args.second,
            getVector = { args.third[it.id] },
            getBaseScore = { bases.getValue(it.id) },
            limit = 3,
        )

        // Default mmrLambda=0.75 penalizes x2's similarity to x1, so the diverse y is second.
        assertEquals(listOf("x1", "y", "x2"), diverse.map { it.id })

        val relevanceFirst = rankCandidates(
            items = args.first,
            profile = args.second,
            getVector = { args.third[it.id] },
            getBaseScore = { bases.getValue(it.id) },
            limit = 3,
            mmrLambda = 1.0,
        )
        assertEquals(listOf("x1", "x2", "y"), relevanceFirst.map { it.id })
    }

    @Test
    fun rankWithProfileEnforcesAuthorCapAndStableTieOrder() {
        val profile = doubleArrayOf(1.0, 0.0)
        val items = listOf(
            post("a1", "a"),
            post("a2", "a"),
            post("a3", "a"),
            post("b1", "b"),
        )
        val bases = mapOf("a1" to 0.9, "a2" to 0.8, "a3" to 0.7, "b1" to 0.1)
        val ranked = rankCandidates(
            items = items,
            profile = profile,
            getVector = { doubleArrayOf(1.0, 0.0) },
            getBaseScore = { bases.getValue(it.id) },
            limit = 3,
            mmrLambda = 1.0,
        )
        assertEquals(listOf("a1", "a2", "b1"), ranked.map { it.id })

        val tied = listOf(post("t1", "x"), post("t2", "y"))
        val tieRanked = rankCandidates(
            items = tied,
            profile = profile,
            getVector = { doubleArrayOf(1.0, 0.0) },
            getBaseScore = { 1.0 },
            limit = 2,
            mmrLambda = 1.0,
        )
        assertEquals(listOf("t1", "t2"), tieRanked.map { it.id })
    }

    @Test
    fun rankWithProfileFallsBackToDirectCosineAboveMatrixThreshold() {
        val items = (0 until 1025).map { post("p$it", null) }
        val vector = doubleArrayOf(1.0, 0.0)
        val ranked = rankCandidates(
            items = items,
            profile = vector,
            getVector = { vector },
            getBaseScore = { 1.0 },
            limit = 2,
        )
        assertEquals(listOf("p0", "p1"), ranked.map { it.id })
    }

    private fun post(id: String, userId: String?): Post = Post(id = id, userId = userId, username = userId ?: "")

    private fun int8Vector(dim: Int, scale: Double, vararg values: Int): EncodedVector {
        val bytes = ByteArray(dim)
        for (i in values.indices) bytes[i] = values[i].toByte()
        return EncodedVector(scale = scale, data = base64(bytes))
    }

    private fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}
