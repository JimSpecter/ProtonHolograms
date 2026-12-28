package com.protonholograms.display

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object Aim {

    class Eye(val x: Double, val y: Double, val z: Double, val yaw: Float, val pitch: Float)

    class Target(val board: Board, val place: Part.Place, val facing: Style.Facing, val halfWidth: Double, val top: Double, val page: Int = 0, val spans: List<Part.Span> = emptyList())

    class Hit(val target: Target, val x: Double, val y: Double, val z: Double, val across: Double, val up: Double, val distance: Double) {

        val line: Int? get() = target.spans.firstOrNull { up >= it.from && up < it.to }?.line
    }

    fun nearest(eye: Eye, targets: List<Target>, reach: Double): Hit? =
        targets.mapNotNull { at(eye, it) }.filter { it.distance <= reach }.minByOrNull { it.distance }

    fun at(eye: Eye, target: Target): Hit? {
        val place = target.place
        val turned = target.facing == Style.Facing.CENTER || target.facing == Style.Facing.VERTICAL
        val tilted = target.facing == Style.Facing.CENTER || target.facing == Style.Facing.HORIZONTAL
        val a = -Math.toRadians(if (turned) eye.yaw - 180.0 else place.yaw.toDouble())
        val b = Math.toRadians(if (tilted) -eye.pitch.toDouble() else 0.0)
        val normalX = sin(a) * cos(b)
        val normalY = -sin(b)
        val normalZ = cos(a) * cos(b)
        val yaw = Math.toRadians(eye.yaw.toDouble())
        val pitch = Math.toRadians(eye.pitch.toDouble())
        val lookX = -sin(yaw) * cos(pitch)
        val lookY = -sin(pitch)
        val lookZ = cos(yaw) * cos(pitch)
        val toward = lookX * normalX + lookY * normalY + lookZ * normalZ
        if (toward > -FLAT) return null
        val distance = ((place.x - eye.x) * normalX + (place.y - eye.y) * normalY + (place.z - eye.z) * normalZ) / toward
        if (distance <= 0) return null
        val x = eye.x + lookX * distance
        val y = eye.y + lookY * distance
        val z = eye.z + lookZ * distance
        val dx = x - place.x
        val dy = y - place.y
        val dz = z - place.z
        val across = dx * cos(a) - dz * sin(a)
        val up = dx * sin(a) * sin(b) + dy * cos(b) + dz * cos(a) * sin(b)
        if (abs(across) > target.halfWidth + EDGE || up < -EDGE || up > target.top + EDGE) return null
        return Hit(target, x, y, z, across, up, distance)
    }

    private const val FLAT = 0.05
    private const val EDGE = 0.05
}
