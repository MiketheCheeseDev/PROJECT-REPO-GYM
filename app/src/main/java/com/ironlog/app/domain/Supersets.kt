package com.ironlog.app.domain

/*
 * Superset rules. Every function takes the superset ids of a routine's or workout's exercises in
 * display order (null = not in a superset) and works on that list alone, so the same rules apply
 * to routines, running workouts and finished ones.
 */

private const val LETTERS = 26

/**
 * Each run of two or more neighbours with the same id stays a superset; runs are numbered 1, 2, 3
 * in order. A lone member, or a run cut off from the rest of its group, loses its id.
 */
fun normalizeSupersets(ids: List<Int?>): List<Int?> {
    val out = MutableList<Int?>(ids.size) { null }
    var next = 1
    var start = 0
    while (start < ids.size) {
        var end = start
        while (end + 1 < ids.size && ids[start] != null && ids[end + 1] == ids[start]) end++
        if (ids[start] != null && end > start) {
            for (i in start..end) out[i] = next
            next++
        }
        start = end + 1
    }
    return out
}

/** Puts the exercise at [index] and the next one, with the rest of both their supersets, into one superset. */
fun linkWithNext(ids: List<Int?>, index: Int): List<Int?> {
    if (index < 0 || index + 1 >= ids.size) return normalizeSupersets(ids)
    val here = ids[index]
    val next = ids[index + 1]
    val target = here ?: next ?: ((ids.filterNotNull().maxOrNull() ?: 0) + 1)
    val joined = ids.mapIndexed { i, id ->
        when {
            i == index || i == index + 1 -> target
            id != null && (id == here || id == next) -> target
            else -> id
        }
    }
    return normalizeSupersets(joined)
}

/** Takes the exercise at [index] out of its superset. A pair dissolves; a longer run may split in two. */
fun unlinkSuperset(ids: List<Int?>, index: Int): List<Int?> =
    normalizeSupersets(ids.mapIndexed { i, id -> if (i == index) null else id })

/** True when there is a next exercise and it is not already in the same superset. */
fun canLinkWithNext(ids: List<Int?>, index: Int): Boolean {
    if (index < 0 || index + 1 >= ids.size) return false
    val here = ids[index]
    return here == null || ids[index + 1] != here
}

/** "Superset A", "Superset B", ... in display order, null for exercises outside a superset. */
fun supersetLabels(ids: List<Int?>): List<String?> {
    val normalized = normalizeSupersets(ids)
    return normalized.map { id -> id?.let { "Superset ${supersetLetter(it)}" } }
}

/** The short name of the [n]th superset (1-based): A to Z, then numbers. */
fun supersetLetter(n: Int): String = if (n in 1..LETTERS) ('A' + (n - 1)).toString() else n.toString()

/** The rest timer runs after a set of an exercise outside a superset, or of the last exercise of one. */
fun restsAfter(ids: List<Int?>, index: Int): Boolean {
    val id = ids.getOrNull(index) ?: return true
    return ids.getOrNull(index + 1) != id
}
