package io.github.mikan256.flaxiapulse.data.repository

import io.github.mikan256.flaxiapulse.data.api.ArcadeGamePage
import io.github.mikan256.flaxiapulse.data.api.FlaxiaApi
import io.github.mikan256.flaxiapulse.data.api.getGames

class GameRepository(private val api: FlaxiaApi) {
    suspend fun getGames(
        shuffle: Boolean = true,
        limit: Int = 20,
        offset: Int? = null,
        token: String? = null,
        cursor: String? = null,
        recommended: Boolean = false,
    ): ArcadeGamePage =
        api.getGames(
            shuffle = shuffle,
            limit = limit,
            offset = offset,
            token = token,
            cursor = cursor,
            recommended = recommended,
        )
}
