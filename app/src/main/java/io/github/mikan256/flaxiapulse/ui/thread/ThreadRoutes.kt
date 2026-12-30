package io.github.mikan256.flaxiapulse.ui.thread

import android.net.Uri

object ThreadRoutes {
    const val ROUTE = "thread/{postId}"
    const val ARG_POST_ID = "postId"

    fun route(postId: String): String = "thread/${Uri.encode(postId)}"
}
