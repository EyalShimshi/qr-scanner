package io.github.eyalshimshi.qrscanner.map

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min

/** A history entry's place on the map, in world coordinates ([TileMath]). */
data class MapPoint(val id: Long, val x: Double, val y: Double)

/** Markers that would overlap on screen, drawn as one: the entries [ids], at their average position. */
data class MapCluster(val x: Double, val y: Double, val ids: List<Long>)

/** The history map's markers (SPEC.md D-39): grouping and framing. Pure, so it's unit-tested. */
object MapMarkers {

    /**
     * Groups [points] whose markers would overlap at [zoom]: each point joins the first group (in the
     * order of [points], newest first in the app) whose first point is less than [cellPixels] screen
     * pixels away, or starts one. A grid of cells that size keeps it linear in the number of points.
     */
    fun cluster(points: List<MapPoint>, zoom: Double, cellPixels: Double): List<MapCluster> {
        if (points.isEmpty()) return emptyList()
        val cell = cellPixels / TileMath.scale(zoom)
        val groups = ArrayList<Group>()
        val grid = HashMap<Long, MutableList<Group>>()
        for (point in points) {
            val column = floor(point.x / cell).toLong()
            val row = floor(point.y / cell).toLong()
            var found: Group? = null
            search@ for (dx in -1L..1L) {
                for (dy in -1L..1L) {
                    for (group in grid[key(column + dx, row + dy)].orEmpty()) {
                        if (hypot(group.anchorX - point.x, group.anchorY - point.y) < cell) {
                            found = group
                            break@search
                        }
                    }
                }
            }
            val group = found ?: Group(point.x, point.y).also {
                groups += it
                grid.getOrPut(key(column, row)) { ArrayList() } += it
            }
            group.members += point
        }
        return groups.map { group ->
            MapCluster(group.members.sumOf { it.x } / group.members.size, group.members.sumOf { it.y } / group.members.size, group.members.map { it.id })
        }
    }

    /**
     * Where to look to see every one of [points] in a [width] × [height] pixel view, [padding] pixels
     * clear of its edges: the center (world coordinates) and zoom, from [minZoom] to [maxZoom] (one
     * point, or points at one spot, get [maxZoom]). Null without points or a view size.
     */
    fun fit(points: List<MapPoint>, width: Int, height: Int, padding: Float, minZoom: Double, maxZoom: Double): Triple<Double, Double, Double>? {
        if (points.isEmpty() || width <= 0 || height <= 0) return null
        val left = points.minOf { it.x }
        val right = points.maxOf { it.x }
        val top = points.minOf { it.y }
        val bottom = points.maxOf { it.y }
        val usableWidth = (width - 2 * padding).coerceAtLeast(1f)
        val usableHeight = (height - 2 * padding).coerceAtLeast(1f)
        val zoomX = if (right > left) log2(usableWidth / (right - left)) else maxZoom
        val zoomY = if (bottom > top) log2(usableHeight / (bottom - top)) else maxZoom
        return Triple((left + right) / 2, (top + bottom) / 2, min(zoomX, zoomY).coerceIn(minZoom, maxZoom))
    }

    private class Group(val anchorX: Double, val anchorY: Double) {
        val members = ArrayList<MapPoint>()
    }

    private fun key(column: Long, row: Long): Long = (column shl 32) xor (row and 0xffffffffL)

    private fun log2(value: Double): Double = ln(value) / ln(2.0)
}
