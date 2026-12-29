package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

/** Navigation is not permission to launch. Only the open, matching sheet may play. */
internal data class KairoSelection(val focusedId: Int? = null, val detailsId: Int? = null) {
    fun focus(id: Int?) = if (focusedId == id) this else KairoSelection(id)
    fun select(id: Int) = KairoSelection(id, id)
    fun close() = copy(detailsId = null)
    fun canPlay(id: Int) = focusedId == id && detailsId == id
}

internal enum class KairoLaunch { NORMAL, RESUME, RESTART }
