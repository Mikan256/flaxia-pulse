package io.github.mikan256.flaxiapulse.ui.arcade

import android.net.Uri

object ArcadeRoutes {
    const val ROUTE = "arcade"
    const val GAME_ROUTE = "game/{postId}"
    const val ARG_POST_ID = "postId"

    fun game(postId: String): String = "game/${Uri.encode(postId)}"
}
