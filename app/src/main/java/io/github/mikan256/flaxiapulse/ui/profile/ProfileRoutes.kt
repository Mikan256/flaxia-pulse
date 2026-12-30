package io.github.mikan256.flaxiapulse.ui.profile

import android.net.Uri

object ProfileRoutes {
    const val ROUTE = "profile/{username}"
    const val ARG_USERNAME = "username"

    fun route(username: String): String = "profile/${Uri.encode(username)}"
}
