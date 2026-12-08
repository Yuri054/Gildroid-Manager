package com.gildroid.home.data

/**
 * The order of the icons along the bottom of the home screen: the Gildroid apps
 * (by package name) and the phone, music and browser buttons, in one set.
 */
object IconOrder {
    const val PHONE = "shortcut:phone"
    const val MUSIC = "shortcut:music"
    const val BROWSER = "shortcut:browser"

    /**
     * [available] (in their default order) arranged as [saved] says. Icons the saved
     * order doesn't know yet, like a newly installed app, go at the end.
     */
    fun arrange(available: List<String>, saved: List<String>?): List<String> {
        if (saved == null) return available
        val here = available.toSet()
        val kept = saved.filter { it in here }.distinct()
        return kept + available.filter { it !in kept }
    }

    /** [order] with [id] moved to [index]: it takes that icon's place, and the ones between shift over. */
    fun move(order: List<String>, id: String, index: Int): List<String> {
        val list = order.toMutableList()
        if (!list.remove(id)) return order
        list.add(index.coerceIn(0, list.size), id)
        return list
    }

    /**
     * What to save after a move: [shown] as arranged, and after it any icons that are
     * hidden right now ([saved] ones not shown), so they keep a place for when they return.
     */
    fun toSave(shown: List<String>, saved: List<String>?): List<String> =
        shown + saved.orEmpty().filter { it !in shown }
}
