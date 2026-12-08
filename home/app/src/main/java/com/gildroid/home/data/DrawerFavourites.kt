package com.gildroid.home.data

/** Something in the app drawer's favourites: an app, or a named group of apps. */
sealed interface Favourite {
    val id: String

    data class App(val key: String) : Favourite {
        override val id: String get() = key
    }

    data class Group(override val id: String, val name: String, val keys: List<String>) : Favourite
}

/**
 * The drawer favourites, kept as one line each: an app's key, or a group as
 * "group", its id, its name and its apps' keys, separated by tabs.
 */
object Favourites {
    private const val GROUP = "group"
    const val DEFAULT_GROUP_NAME = "Group"

    fun decode(lines: List<String>): List<Favourite> = lines.mapNotNull { line ->
        val parts = line.split('\t')
        when {
            parts[0] == GROUP && parts.size >= 4 -> {
                val keys = parts.drop(3).filter { it.isNotEmpty() }.distinct()
                if (keys.isEmpty()) null else Favourite.Group(parts[1], parts[2], keys)
            }
            line.isNotEmpty() && '\t' !in line -> Favourite.App(line)
            else -> null
        }
    }

    fun encode(list: List<Favourite>): List<String> = list.map {
        when (it) {
            is Favourite.App -> it.key
            is Favourite.Group -> (listOf(GROUP, it.id, clean(it.name)) + it.keys).joinToString("\t")
        }
    }

    private fun clean(name: String) = name.replace('\t', ' ').replace('\n', ' ')

    fun contains(list: List<Favourite>, key: String): Boolean =
        list.any { it is Favourite.App && it.key == key || it is Favourite.Group && key in it.keys }

    fun add(list: List<Favourite>, key: String): List<Favourite> =
        if (contains(list, key)) list else list + Favourite.App(key)

    /** Takes [key] out wherever it is; a group left with one app becomes just that app. */
    fun remove(list: List<Favourite>, key: String): List<Favourite> = list.mapNotNull {
        when (it) {
            is Favourite.App -> it.takeIf { a -> a.key != key }
            is Favourite.Group -> shrink(it.copy(keys = it.keys - key))
        }
    }

    private fun shrink(group: Favourite.Group): Favourite? = when (group.keys.size) {
        0 -> null
        1 -> Favourite.App(group.keys[0])
        else -> group
    }

    /**
     * Puts the favourites named in [ids] in that order, in the places they took up.
     * Ones not named (not shown just now) stay where they are.
     */
    fun reorder(list: List<Favourite>, ids: List<String>): List<Favourite> {
        val byId = list.associateBy { it.id }
        val wanted = ids.mapNotNull { byId[it] }.distinctBy { it.id }
        val named = wanted.map { it.id }.toSet()
        val queue = ArrayDeque(wanted)
        return list.map { if (it.id in named) queue.removeFirst() else it }
    }

    /**
     * Drops the app [draggedId] onto [targetId]: onto an app, the two become a new
     * group with [newId], where the target was; onto a group, the app joins it.
     */
    fun group(list: List<Favourite>, draggedId: String, targetId: String, newId: String): List<Favourite> {
        val dragged = list.firstOrNull { it.id == draggedId } as? Favourite.App ?: return list
        if (draggedId == targetId) return list
        return list.mapNotNull {
            when {
                it.id == draggedId -> null
                it.id == targetId && it is Favourite.App -> Favourite.Group(newId, DEFAULT_GROUP_NAME, listOf(it.key, dragged.key))
                it.id == targetId && it is Favourite.Group -> it.copy(keys = (it.keys + dragged.key).distinct())
                else -> it
            }
        }
    }

    /** Splits a group back into its apps, where it was. */
    fun ungroup(list: List<Favourite>, groupId: String): List<Favourite> = list.flatMap {
        if (it is Favourite.Group && it.id == groupId) it.keys.map(Favourite::App) else listOf(it)
    }

    fun rename(list: List<Favourite>, groupId: String, name: String): List<Favourite> =
        list.map { if (it is Favourite.Group && it.id == groupId) it.copy(name = clean(name)) else it }

    /** Takes [key] out of a group, putting it just after the group. */
    fun takeOut(list: List<Favourite>, groupId: String, key: String): List<Favourite> = list.flatMap {
        if (it is Favourite.Group && it.id == groupId && key in it.keys) {
            listOfNotNull(shrink(it.copy(keys = it.keys - key)), Favourite.App(key))
        } else listOf(it)
    }
}
