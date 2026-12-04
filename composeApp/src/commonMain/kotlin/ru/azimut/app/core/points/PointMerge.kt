package ru.azimut.app.core.points

import ru.azimut.app.core.model.Waypoint

/**
 * Merges freshly imported waypoints into the existing list without the duplication that
 * mass imports produce: the same POI usually has a different generated id on every import
 * (or a stable id when it comes from the same file), so both id and content are checked.
 *
 * Duplicate key: name + coordinates rounded to ~1 m + category. Imported records win over
 * older ones with the same id, so repeated imports refresh the data instead of cloning it.
 */
object PointMerge {
    fun merge(
        existing: List<Waypoint>,
        incoming: List<Waypoint>,
    ): List<Waypoint> {
        if (incoming.isEmpty()) return existing
        val incomingIds = incoming.mapTo(HashSet()) { it.id }
        val incomingKeys = incoming.mapTo(HashSet()) { key(it) }
        val seen = HashSet<Long>(existing.size + incoming.size)
        val result = ArrayList<Waypoint>(existing.size + incoming.size)
        existing.forEach { point ->
            // Drop old copies of what is being imported: same id or the same place.
            if (point.id in incomingIds || key(point) in incomingKeys) return@forEach
            if (seen.add(key(point))) result.add(point)
        }
        incoming.forEach { point ->
            if (seen.add(key(point))) result.add(point)
        }
        return result
    }

    /** Cheap content key: name + ~1 m coordinates + category. */
    private fun key(point: Waypoint): Long {
        var hash = point.name.hashCode().toLong()
        hash = hash * 31 + (point.lat * 100_000).toLong()
        hash = hash * 31 + (point.lon * 100_000).toLong()
        hash = hash * 31 + point.category.hashCode()
        return hash
    }
}
