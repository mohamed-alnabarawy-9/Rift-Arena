package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.model.WeaponMeshStyle
import com.example.data.model.WeaponSpec
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real software-projected 3D triangle/quad mesh representation of every weapon
 * in the RIFT ARENA arsenal. Uses true 3D vertices, face normals, Painter's Z-sorting,
 * directional + rim + Blinn-Phong metallic specular shading, and subtle emerald energy lines.
 */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
    fun normalized(): Vec3 {
        val len = sqrt(x * x + y * y + z * z)
        return if (len > 1e-5f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 1f)
    }
}

enum class MaterialKind {
    GUNMETAL,
    DARK_POLYMER,
    BRUSHED_STEEL,
    CARBON_GRIP,
    OPTIC_GLASS,
    EMISSIVE_ENERGY
}

data class MeshFace(
    val verts: List<Vec3>,
    val material: MaterialKind,
    val baseColor: Color
)

data class WeaponMesh3D(
    val faces: List<MeshFace>,
    val muzzleTip: Vec3,
    val boundingRadius: Float
)

object WeaponMeshBuilder {
    private fun boxFaces(
        cx: Float,
        cy: Float,
        cz: Float,
        hx: Float,
        hy: Float,
        hz: Float,
        material: MaterialKind,
        color: Color
    ): List<MeshFace> {
        val p000 = Vec3(cx - hx, cy - hy, cz - hz)
        val p001 = Vec3(cx - hx, cy - hy, cz + hz)
        val p010 = Vec3(cx - hx, cy + hy, cz - hz)
        val p011 = Vec3(cx - hx, cy + hy, cz + hz)
        val p100 = Vec3(cx + hx, cy - hy, cz - hz)
        val p101 = Vec3(cx + hx, cy - hy, cz + hz)
        val p110 = Vec3(cx + hx, cy + hy, cz - hz)
        val p111 = Vec3(cx + hx, cy + hy, cz + hz)

        return listOf(
            MeshFace(listOf(p001, p101, p111, p011), material, color), // front
            MeshFace(listOf(p100, p000, p010, p110), material, color), // back
            MeshFace(listOf(p101, p100, p110, p111), material, color), // right
            MeshFace(listOf(p000, p001, p011, p010), material, color), // left
            MeshFace(listOf(p011, p111, p110, p010), material, color), // top
            MeshFace(listOf(p000, p100, p101, p001), material, color)  // bottom
        )
    }

    /**
     * Builds a prism tilted in the XY plane (useful for pistol grips, angled mags, stocks, blades).
     */
    private fun tiltedBarFaces(
        p0x: Float,
        p0y: Float,
        p1x: Float,
        p1y: Float,
        halfThickness: Float,
        cz: Float,
        hz: Float,
        material: MaterialKind,
        color: Color
    ): List<MeshFace> {
        val dx = p1x - p0x
        val dy = p1y - p0y
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
        val nx = -dy / len * halfThickness
        val ny = dx / len * halfThickness

        val f0 = Vec3(p0x + nx, p0y + ny, cz + hz)
        val f1 = Vec3(p1x + nx, p1y + ny, cz + hz)
        val f2 = Vec3(p1x - nx, p1y - ny, cz + hz)
        val f3 = Vec3(p0x - nx, p0y - ny, cz + hz)

        val b0 = Vec3(p0x + nx, p0y + ny, cz - hz)
        val b1 = Vec3(p1x + nx, p1y + ny, cz - hz)
        val b2 = Vec3(p1x - nx, p1y - ny, cz - hz)
        val b3 = Vec3(p0x - nx, p0y - ny, cz - hz)

        return listOf(
            MeshFace(listOf(f0, f1, f2, f3), material, color),
            MeshFace(listOf(b3, b2, b1, b0), material, color),
            MeshFace(listOf(f0, b0, b1, f1), material, color),
            MeshFace(listOf(f1, b1, b2, f2), material, color),
            MeshFace(listOf(f2, b2, b3, f3), material, color),
            MeshFace(listOf(f3, b3, b0, f0), material, color)
        )
    }

    fun build(weapon: WeaponSpec): WeaponMesh3D {
        val metal = weapon.metalTint
        val steel = Color(0xFF475569)
        val darkMetal = Color(0xFF171C21)
        val grip = Color(0xFF1D2227)
        val optic = Color(0xFF0E7490)
        val accent = weapon.accentColor

        val faces = mutableListOf<MeshFace>()
        var muzzle = Vec3(1.15f, 0.08f, 0f)

        fun add(list: List<MeshFace>) = faces.addAll(list)
        fun addBox(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, mat: MaterialKind, c: Color) =
            add(boxFaces(cx, cy, cz, hx, hy, hz, mat, c))
        fun addGrip(x: Float, yTop: Float, yBot: Float, lean: Float = -0.14f, hz: Float = 0.065f) =
            add(tiltedBarFaces(x, yTop, x + lean, yBot, 0.065f, 0f, hz, MaterialKind.CARBON_GRIP, grip))
        fun addEnergyStrip(cx: Float, cy: Float, lengthHalf: Float, hz: Float = 0.095f) =
            addBox(cx, cy, 0f, lengthHalf, 0.015f, hz, MaterialKind.EMISSIVE_ENERGY, accent)

        when (weapon.meshStyle) {
            WeaponMeshStyle.AR_M4 -> {
                // Detailed M4/AR matte-black upper & lower receiver matching reference silhouette
                addBox(-0.12f, 0.06f, 0f, 0.36f, 0.112f, 0.092f, MaterialKind.GUNMETAL, metal)
                addBox(-0.08f, -0.02f, 0f, 0.24f, 0.055f, 0.082f, MaterialKind.DARK_POLYMER, darkMetal)
                // Slotted M-LOK handguard shroud with top/bottom vents
                addBox(0.54f, 0.078f, 0f, 0.32f, 0.074f, 0.078f, MaterialKind.DARK_POLYMER, darkMetal)
                addBox(0.42f, 0.078f, 0f, 0.07f, 0.025f, 0.082f, MaterialKind.GUNMETAL, metal)
                addBox(0.62f, 0.078f, 0f, 0.07f, 0.025f, 0.082f, MaterialKind.GUNMETAL, metal)
                // Tapered steel barrel & slotted muzzle brake
                addBox(1.04f, 0.085f, 0f, 0.24f, 0.030f, 0.030f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(1.29f, 0.085f, 0f, 0.055f, 0.044f, 0.044f, MaterialKind.GUNMETAL, darkMetal)
                // Full-length top Picatinny rail + tactical iron rear & front sights
                addBox(0.20f, 0.178f, 0f, 0.62f, 0.022f, 0.056f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.34f, 0.235f, 0f, 0.048f, 0.052f, 0.068f, MaterialKind.GUNMETAL, darkMetal) // Rear aperture ring
                addBox(0.80f, 0.232f, 0f, 0.026f, 0.048f, 0.032f, MaterialKind.BRUSHED_STEEL, steel) // Front sight post
                // Skeletal buttstock & buffer tube
                addBox(-0.64f, 0.075f, 0f, 0.18f, 0.042f, 0.044f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.88f, 0.04f, 0f, 0.14f, 0.125f, 0.068f, MaterialKind.DARK_POLYMER, darkMetal)
                addBox(-1.02f, 0.01f, 0f, 0.035f, 0.148f, 0.072f, MaterialKind.CARBON_GRIP, grip)
                // Angled pistol grip, trigger guard, curved PMAG magazine
                addGrip(-0.28f, -0.04f, -0.36f, -0.15f, 0.066f)
                addBox(-0.10f, -0.12f, 0f, 0.09f, 0.018f, 0.035f, MaterialKind.DARK_POLYMER, darkMetal)
                add(tiltedBarFaces(0.08f, -0.04f, 0.16f, -0.40f, 0.068f, 0f, 0.058f, MaterialKind.DARK_POLYMER, darkMetal))
                addBox(0.11f, -0.22f, 0f, 0.062f, 0.012f, 0.062f, MaterialKind.GUNMETAL, metal)
                addEnergyStrip(0.54f, 0.115f, 0.24f, 0.082f)
                muzzle = Vec3(1.36f, 0.085f, 0f)
            }
            WeaponMeshStyle.AR_AK -> {
                addBox(-0.08f, 0.05f, 0f, 0.44f, 0.115f, 0.092f, MaterialKind.GUNMETAL, metal)
                addBox(0.58f, 0.07f, 0f, 0.26f, 0.085f, 0.080f, MaterialKind.CARBON_GRIP, Color(0xFF3E3128))
                addBox(1.06f, 0.08f, 0f, 0.26f, 0.034f, 0.034f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(0.84f, 0.14f, 0f, 0.18f, 0.030f, 0.030f, MaterialKind.GUNMETAL, darkMetal)
                add(tiltedBarFaces(-0.50f, 0.06f, -0.98f, -0.08f, 0.085f, 0f, 0.065f, MaterialKind.CARBON_GRIP, Color(0xFF3E3128)))
                addGrip(-0.26f, -0.04f, -0.34f, -0.16f)
                add(tiltedBarFaces(0.10f, -0.04f, 0.24f, -0.44f, 0.070f, 0f, 0.056f, MaterialKind.GUNMETAL, darkMetal))
                addBox(1.18f, 0.18f, 0f, 0.025f, 0.07f, 0.025f, MaterialKind.BRUSHED_STEEL, steel)
                addEnergyStrip(0.02f, 0.08f, 0.28f, 0.098f)
                muzzle = Vec3(1.34f, 0.08f, 0f)
            }
            WeaponMeshStyle.AR_SCAR -> {
                addBox(0.06f, 0.08f, 0f, 0.56f, 0.12f, 0.098f, MaterialKind.GUNMETAL, metal)
                addBox(0.86f, 0.08f, 0f, 0.26f, 0.038f, 0.038f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(0.18f, 0.21f, 0f, 0.50f, 0.022f, 0.06f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.74f, 0.07f, 0f, 0.24f, 0.10f, 0.075f, MaterialKind.DARK_POLYMER, darkMetal)
                addBox(-0.98f, 0.03f, 0f, 0.055f, 0.16f, 0.075f, MaterialKind.CARBON_GRIP, grip)
                addGrip(-0.28f, -0.04f, -0.34f)
                addBox(0.08f, -0.22f, 0f, 0.072f, 0.19f, 0.058f, MaterialKind.DARK_POLYMER, darkMetal)
                addEnergyStrip(0.18f, 0.09f, 0.40f, 0.104f)
                muzzle = Vec3(1.16f, 0.08f, 0f)
            }
            WeaponMeshStyle.SMG_MP40 -> {
                addBox(0.05f, 0.06f, 0f, 0.42f, 0.088f, 0.078f, MaterialKind.GUNMETAL, metal)
                addBox(0.68f, 0.07f, 0f, 0.22f, 0.032f, 0.032f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.56f, 0.08f, 0f, 0.22f, 0.028f, 0.028f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.78f, 0.02f, 0f, 0.04f, 0.12f, 0.045f, MaterialKind.BRUSHED_STEEL, steel)
                addGrip(-0.20f, -0.02f, -0.30f, -0.10f, 0.058f)
                addBox(0.24f, -0.26f, 0f, 0.048f, 0.24f, 0.046f, MaterialKind.DARK_POLYMER, darkMetal)
                addEnergyStrip(0.08f, 0.08f, 0.28f, 0.084f)
                muzzle = Vec3(0.92f, 0.07f, 0f)
            }
            WeaponMeshStyle.SMG_P90 -> {
                addBox(-0.08f, 0.04f, 0f, 0.56f, 0.145f, 0.10f, MaterialKind.DARK_POLYMER, metal)
                addBox(0.02f, 0.21f, 0f, 0.42f, 0.042f, 0.088f, MaterialKind.GUNMETAL, steel) // top mag
                addBox(0.60f, 0.07f, 0f, 0.14f, 0.035f, 0.035f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.04f, 0.28f, 0f, 0.09f, 0.042f, 0.055f, MaterialKind.GUNMETAL, darkMetal)
                addBox(0.30f, -0.10f, 0f, 0.10f, 0.09f, 0.06f, MaterialKind.CARBON_GRIP, grip) // thumbhole
                addEnergyStrip(0.02f, 0.09f, 0.40f, 0.106f)
                muzzle = Vec3(0.76f, 0.07f, 0f)
            }
            WeaponMeshStyle.SMG_MP5 -> {
                addBox(-0.02f, 0.06f, 0f, 0.36f, 0.105f, 0.082f, MaterialKind.GUNMETAL, metal)
                addBox(0.46f, 0.06f, 0f, 0.18f, 0.078f, 0.075f, MaterialKind.CARBON_GRIP, darkMetal)
                addBox(0.78f, 0.08f, 0f, 0.16f, 0.038f, 0.038f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.56f, 0.07f, 0f, 0.18f, 0.030f, 0.030f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.75f, 0.02f, 0f, 0.045f, 0.125f, 0.055f, MaterialKind.CARBON_GRIP, grip)
                addGrip(-0.22f, -0.04f, -0.32f, -0.11f, 0.058f)
                add(tiltedBarFaces(0.14f, -0.03f, 0.24f, -0.38f, 0.050f, 0f, 0.048f, MaterialKind.DARK_POLYMER, darkMetal))
                addEnergyStrip(0.14f, 0.08f, 0.30f, 0.089f)
                muzzle = Vec3(0.96f, 0.08f, 0f)
            }
            WeaponMeshStyle.SNIPER_AWM -> {
                addBox(-0.18f, 0.04f, 0f, 0.58f, 0.095f, 0.078f, MaterialKind.GUNMETAL, metal)
                addBox(0.84f, 0.07f, 0f, 0.52f, 0.032f, 0.032f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(1.38f, 0.07f, 0f, 0.06f, 0.048f, 0.048f, MaterialKind.DARK_POLYMER, darkMetal) // brake
                addBox(-0.08f, 0.23f, 0f, 0.36f, 0.055f, 0.058f, MaterialKind.GUNMETAL, darkMetal) // scope
                addBox(0.28f, 0.23f, 0f, 0.025f, 0.068f, 0.068f, MaterialKind.OPTIC_GLASS, optic)
                addBox(-0.92f, 0.02f, 0f, 0.24f, 0.095f, 0.065f, MaterialKind.DARK_POLYMER, darkMetal)
                addGrip(-0.34f, -0.05f, -0.34f)
                addBox(-0.02f, -0.14f, 0f, 0.065f, 0.12f, 0.052f, MaterialKind.DARK_POLYMER, darkMetal)
                add(tiltedBarFaces(0.42f, 0.00f, 0.52f, -0.34f, 0.024f, 0f, 0.048f, MaterialKind.BRUSHED_STEEL, steel))
                addEnergyStrip(0.05f, 0.06f, 0.36f, 0.084f)
                muzzle = Vec3(1.44f, 0.07f, 0f)
            }
            WeaponMeshStyle.SNIPER_M82B -> {
                addBox(-0.12f, 0.06f, 0f, 0.62f, 0.12f, 0.098f, MaterialKind.GUNMETAL, metal)
                addBox(0.92f, 0.075f, 0f, 0.48f, 0.044f, 0.044f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(1.42f, 0.075f, 0f, 0.085f, 0.072f, 0.078f, MaterialKind.DARK_POLYMER, darkMetal) // big brake
                addBox(-0.04f, 0.26f, 0f, 0.38f, 0.060f, 0.062f, MaterialKind.GUNMETAL, darkMetal)
                addBox(0.34f, 0.26f, 0f, 0.025f, 0.072f, 0.072f, MaterialKind.OPTIC_GLASS, optic)
                addBox(-0.88f, 0.03f, 0f, 0.24f, 0.12f, 0.082f, MaterialKind.CARBON_GRIP, grip)
                addGrip(-0.34f, -0.05f, -0.35f)
                addBox(0.04f, -0.20f, 0f, 0.10f, 0.16f, 0.068f, MaterialKind.DARK_POLYMER, darkMetal)
                addEnergyStrip(0.10f, 0.08f, 0.44f, 0.104f)
                muzzle = Vec3(1.50f, 0.075f, 0f)
            }
            WeaponMeshStyle.SNIPER_ENERGY -> {
                addBox(-0.14f, 0.05f, 0f, 0.56f, 0.105f, 0.092f, MaterialKind.GUNMETAL, metal)
                // Split magnetic rails
                addBox(0.84f, 0.125f, 0f, 0.50f, 0.028f, 0.038f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(0.84f, 0.015f, 0f, 0.50f, 0.028f, 0.038f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(0.82f, 0.07f, 0f, 0.48f, 0.018f, 0.022f, MaterialKind.EMISSIVE_ENERGY, accent)
                addBox(-0.02f, 0.24f, 0f, 0.34f, 0.05f, 0.055f, MaterialKind.DARK_POLYMER, darkMetal)
                addBox(0.32f, 0.24f, 0f, 0.02f, 0.052f, 0.052f, MaterialKind.EMISSIVE_ENERGY, accent)
                addBox(-0.88f, 0.02f, 0f, 0.22f, 0.095f, 0.070f, MaterialKind.DARK_POLYMER, darkMetal)
                addGrip(-0.34f, -0.05f, -0.34f)
                muzzle = Vec3(1.36f, 0.07f, 0f)
            }
            WeaponMeshStyle.PISTOL_DEAGLE -> {
                addBox(0.14f, 0.14f, 0f, 0.54f, 0.145f, 0.115f, MaterialKind.BRUSHED_STEEL, metal)
                addBox(0.16f, -0.02f, 0f, 0.44f, 0.055f, 0.092f, MaterialKind.GUNMETAL, darkMetal)
                addGrip(-0.22f, -0.02f, -0.52f, -0.18f, 0.092f)
                addEnergyStrip(0.22f, 0.14f, 0.34f, 0.122f)
                muzzle = Vec3(0.70f, 0.15f, 0f)
            }
            WeaponMeshStyle.PISTOL_G18 -> {
                // Compact semi-auto black/gunmetal slide with serrations & ergonomic polymer frame
                addBox(0.08f, 0.155f, 0f, 0.44f, 0.112f, 0.096f, MaterialKind.GUNMETAL, metal)
                addBox(0.18f, 0.268f, 0f, 0.34f, 0.012f, 0.072f, MaterialKind.BRUSHED_STEEL, steel) // top bevel flat
                // Slide rear serration ribs
                addBox(-0.26f, 0.155f, 0f, 0.018f, 0.092f, 0.102f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(-0.19f, 0.155f, 0f, 0.018f, 0.092f, 0.102f, MaterialKind.BRUSHED_STEEL, steel)
                // Steel barrel tip slightly protruding
                addBox(0.53f, 0.14f, 0f, 0.045f, 0.046f, 0.046f, MaterialKind.BRUSHED_STEEL, steel)
                // Polymer lower frame & trigger guard
                addBox(0.06f, 0.005f, 0f, 0.40f, 0.052f, 0.084f, MaterialKind.DARK_POLYMER, darkMetal)
                addBox(0.08f, -0.105f, 0f, 0.11f, 0.020f, 0.048f, MaterialKind.DARK_POLYMER, darkMetal)
                // Textured ergonomic grip + mag baseplate
                addGrip(-0.20f, -0.01f, -0.48f, -0.15f, 0.082f)
                addBox(-0.36f, -0.52f, 0f, 0.080f, 0.042f, 0.076f, MaterialKind.GUNMETAL, darkMetal)
                // Subtle rear & front sight blocks
                addBox(-0.30f, 0.285f, 0f, 0.032f, 0.028f, 0.068f, MaterialKind.GUNMETAL, darkMetal)
                addBox(0.46f, 0.285f, 0f, 0.020f, 0.028f, 0.022f, MaterialKind.BRUSHED_STEEL, steel)
                addEnergyStrip(0.14f, 0.15f, 0.20f, 0.100f)
                muzzle = Vec3(0.58f, 0.145f, 0f)
            }
            WeaponMeshStyle.PISTOL_ENERGY -> {
                addBox(0.10f, 0.14f, 0f, 0.46f, 0.125f, 0.096f, MaterialKind.GUNMETAL, metal)
                addBox(0.32f, 0.14f, 0f, 0.24f, 0.040f, 0.105f, MaterialKind.EMISSIVE_ENERGY, accent)
                addBox(0.06f, 0.00f, 0f, 0.38f, 0.045f, 0.082f, MaterialKind.BRUSHED_STEEL, steel)
                addGrip(-0.22f, -0.02f, -0.48f, -0.15f, 0.080f)
                muzzle = Vec3(0.58f, 0.14f, 0f)
            }
            WeaponMeshStyle.LMG_M249 -> {
                addBox(-0.04f, 0.07f, 0f, 0.56f, 0.135f, 0.11f, MaterialKind.GUNMETAL, metal)
                addBox(0.76f, 0.085f, 0f, 0.34f, 0.048f, 0.048f, MaterialKind.BRUSHED_STEEL, steel)
                addBox(0.14f, -0.20f, 0.0f, 0.18f, 0.18f, 0.14f, MaterialKind.DARK_POLYMER, darkMetal) // box mag
                addBox(-0.80f, 0.04f, 0f, 0.24f, 0.10f, 0.075f, MaterialKind.CARBON_GRIP, grip)
                addGrip(-0.32f, -0.05f, -0.35f)
                add(tiltedBarFaces(0.62f, 0.00f, 0.72f, -0.32f, 0.028f, 0f, 0.06f, MaterialKind.BRUSHED_STEEL, steel))
                addEnergyStrip(0.12f, 0.09f, 0.40f, 0.116f)
                muzzle = Vec3(1.14f, 0.085f, 0f)
            }
        }

        // Compute bounding radius so previews fit crisply at any aspect ratio
        var maxDist = 0.5f
        for (f in faces) {
            for (v in f.verts) {
                val d = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
                if (d > maxDist) maxDist = d
            }
        }

        return WeaponMesh3D(faces = faces, muzzleTip = muzzle, boundingRadius = maxDist)
    }
}

private data class ProjectedFace(
    val pts: List<Offset>,
    val depth: Float,
    val fillColor: Color,
    val strokeColor: Color,
    val emissive: Boolean
)

private fun rotatePoint(v: Vec3, yawRad: Float, pitchRad: Float, rollRad: Float = 0f): Vec3 {
    val cy = cos(yawRad)
    val sy = sin(yawRad)
    val x1 = v.x * cy + v.z * sy
    val z1 = -v.x * sy + v.z * cy
    val y1 = v.y

    val cp = cos(pitchRad)
    val sp = sin(pitchRad)
    val y2 = y1 * cp - z1 * sp
    val z2 = y1 * sp + z1 * cp
    val x2 = x1

    if (rollRad == 0f) return Vec3(x2, y2, z2)
    val cr = cos(rollRad)
    val sr = sin(rollRad)
    return Vec3(x2 * cr - y2 * sr, x2 * sr + y2 * cr, z2)
}

private fun shadeMaterial(
    normal: Vec3,
    material: MaterialKind,
    baseColor: Color,
    accentGlow: Float
): Color {
    val keyLight = Vec3(0.45f, 0.72f, 0.52f).normalized()
    val rimLight = Vec3(-0.65f, 0.25f, -0.72f).normalized()
    val viewDir = Vec3(0f, 0f, 1f)

    if (material == MaterialKind.EMISSIVE_ENERGY) {
        val boost = (0.85f + 0.25f * accentGlow).coerceIn(0.6f, 1.3f)
        return Color(
            red = (baseColor.red * boost).coerceIn(0f, 1f),
            green = (baseColor.green * boost).coerceIn(0f, 1f),
            blue = (baseColor.blue * boost).coerceIn(0f, 1f),
            alpha = 0.96f
        )
    }

    val diff = max(0f, normal.dot(keyLight))
    val rim = max(0f, normal.dot(rimLight)) * when (material) {
        MaterialKind.BRUSHED_STEEL -> 0.45f
        MaterialKind.GUNMETAL -> 0.28f
        else -> 0.14f
    }

    val halfVec = (keyLight + viewDir).normalized()
    val ndh = max(0f, normal.dot(halfVec))
    val specPow = when (material) {
        MaterialKind.BRUSHED_STEEL -> 18f
        MaterialKind.OPTIC_GLASS -> 28f
        MaterialKind.GUNMETAL -> 12f
        else -> 6f
    }
    var spec = 1f
    val iter = specPow.toInt().coerceIn(2, 24)
    repeat(iter) { spec *= ndh }
    spec *= when (material) {
        MaterialKind.BRUSHED_STEEL -> 0.65f
        MaterialKind.OPTIC_GLASS -> 0.80f
        MaterialKind.GUNMETAL -> 0.36f
        else -> 0.10f
    }

    val ambient = 0.28f
    val brightness = ambient + diff * 0.72f + rim
    return Color(
        red = (baseColor.red * brightness + spec).coerceIn(0f, 1f),
        green = (baseColor.green * brightness + spec).coerceIn(0f, 1f),
        blue = (baseColor.blue * brightness + spec * 1.05f).coerceIn(0f, 1f),
        alpha = if (material == MaterialKind.OPTIC_GLASS) 0.82f else 1f
    )
}

private fun DrawScope.drawWeaponMesh3D(
    mesh: WeaponMesh3D,
    yawRad: Float,
    pitchRad: Float,
    rollRad: Float,
    scaleFactor: Float,
    center: Offset,
    accentGlow: Float,
    cameraDist: Float = 4.2f
): Offset {
    val projected = ArrayList<ProjectedFace>(mesh.faces.size)
    val fov = min(size.width, size.height) * scaleFactor

    for (face in mesh.faces) {
        val rotVerts = face.verts.map { rotatePoint(it, yawRad, pitchRad, rollRad) }
        val e1 = rotVerts[1] - rotVerts[0]
        val e2 = rotVerts[2] - rotVerts[0]
        val normal = e1.cross(e2).normalized()

        // Slight back-face culling (keep very thin edges visible by using forgiving threshold)
        val avgZ = rotVerts.sumOf { it.z.toDouble() }.toFloat() / rotVerts.size
        if (normal.z < -0.25f && face.material != MaterialKind.EMISSIVE_ENERGY) continue

        val pts = rotVerts.map { v ->
            val denom = (cameraDist - v.z).coerceAtLeast(0.8f)
            val pScale = fov / denom
            Offset(center.x + v.x * pScale, center.y - v.y * pScale)
        }
        val shaded = shadeMaterial(normal, face.material, face.baseColor, accentGlow)
        val stroke = if (face.material == MaterialKind.EMISSIVE_ENERGY) {
            face.baseColor.copy(alpha = 0.85f)
        } else {
            Color(0xFF0A0F14).copy(alpha = 0.45f)
        }
        projected.add(
            ProjectedFace(
                pts = pts,
                depth = avgZ,
                fillColor = shaded,
                strokeColor = stroke,
                emissive = face.material == MaterialKind.EMISSIVE_ENERGY
            )
        )
    }

    projected.sortBy { it.depth }
    val path = Path()
    for (pf in projected) {
        if (pf.pts.size < 3) continue
        path.reset()
        path.moveTo(pf.pts[0].x, pf.pts[0].y)
        for (i in 1 until pf.pts.size) path.lineTo(pf.pts[i].x, pf.pts[i].y)
        path.close()
        drawPath(path = path, color = pf.fillColor)
        drawPath(
            path = path,
            color = pf.strokeColor,
            style = Stroke(width = if (pf.emissive) 1.5f else 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    val rotMuzzle = rotatePoint(mesh.muzzleTip, yawRad, pitchRad, rollRad)
    val denom = (cameraDist - rotMuzzle.z).coerceAtLeast(0.8f)
    val pScale = fov / denom
    return Offset(center.x + rotMuzzle.x * pScale, center.y - rotMuzzle.y * pScale)
}

/**
 * Interactive 3D weapon preview widget used inside WeaponsArsenalScreen, HomeScreen,
 * and weapon cards. Users can drag to rotate any of the 13 metallic 3D weapons in full 360°.
 */
@Composable
fun Weapon3DPreview(
    weapon: WeaponSpec,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    autoRotate: Boolean = true,
    initialYawDeg: Float = -24f,
    initialPitchDeg: Float = 12f
) {
    val mesh = remember(weapon.id) { WeaponMeshBuilder.build(weapon) }
    var userYaw by remember(weapon.id) { mutableFloatStateOf(initialYawDeg) }
    var userPitch by remember(weapon.id) { mutableFloatStateOf(initialPitchDeg) }

    val transition = rememberInfiniteTransition(label = "weapon3d")
    val spinDeg by transition.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "spin"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    val gestureMod = if (interactive) {
        Modifier.pointerInput(weapon.id) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                userYaw = (userYaw + dragAmount.x * 0.65f) % 360f
                userPitch = (userPitch + dragAmount.y * 0.45f).coerceIn(-52f, 52f)
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF19242C), Color(0xFF0D1318), Color(0xFF070A0D))
                )
            )
            .border(1.dp, weapon.accentColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .semantics { contentDescription = "معاينة ثلاثية الأبعاد لسلاح ${weapon.nameAr}" }
            .then(gestureMod)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.52f

            // Subtle tactical blueprint floor grid
            for (i in 1..7) {
                val x = size.width * i / 8f
                drawLine(
                    color = weapon.accentColor.copy(alpha = 0.06f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
            }
            for (j in 1..3) {
                val y = size.height * j / 4f
                drawLine(
                    color = weapon.accentColor.copy(alpha = 0.05f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
            }
            // Ambient metallic studio rim halo
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(weapon.accentColor.copy(alpha = 0.18f + glowPulse * 0.08f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = max(size.width, size.height) * 0.48f
                ),
                radius = max(size.width, size.height) * 0.48f,
                center = Offset(cx, cy)
            )

            val yaw = Math.toRadians(((userYaw + if (autoRotate) spinDeg else 0f)).toDouble()).toFloat()
            val pitch = Math.toRadians(userPitch.toDouble()).toFloat()
            val dynamicScale = (3.45f / mesh.boundingRadius).coerceIn(1.9f, 3.6f)

            drawWeaponMesh3D(
                mesh = mesh,
                yawRad = yaw,
                pitchRad = pitch,
                rollRad = 0f,
                scaleFactor = dynamicScale,
                center = Offset(cx, cy),
                accentGlow = glowPulse
            )
        }
    }
}

/**
 * First-person animated 3D weapon held by two realistic tactical gloved hands & forearms
 * anchored at the bottom-center of the screen pointing straight toward the center crosshair.
 * Features green tritium iron sights, progressive recoil kick, reload tilt/drop, bolt-cycle
 * motion for sniper rifles, ejecting brass shell casings, and starburst muzzle flash.
 */
@Composable
fun FirstPersonWeapon3DView(
    weapon: WeaponSpec,
    recoil: Float,
    muzzleFlash: Boolean,
    reloading: Boolean,
    modifier: Modifier = Modifier,
    boltCycling: Boolean = false,
    shellProgress: Float = 0f,
    crouching: Boolean = false,
    tiltRollDeg: Float = 0f,
    tiltPitchDeg: Float = 0f,
    aimFocused: Boolean = false,
    switchProgress: Float = 0f,
    highQuality: Boolean = true
) {
    val mesh = remember(weapon.id) { WeaponMeshBuilder.build(weapon) }
    val transition = rememberInfiniteTransition(label = "fp_sway")
    val sway by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (aimFocused) 3400 else 2500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sway"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val reloadDrop = if (reloading) h * 0.24f else 0f
        val switchDrop = switchProgress.coerceIn(0f, 1f) * h * 0.48f
        val crouchDrop = if (crouching) h * 0.04f else 0f
        val boltTilt = if (boltCycling) 14f else 0f
        val kickBack = recoil * h * (if (aimFocused) 0.075f else 0.115f)
        val deviceSwayX = if (highQuality) (tiltRollDeg.coerceIn(-25f, 25f) * 0.9f) else 0f
        val deviceSwayY = if (highQuality) (tiltPitchDeg.coerceIn(-20f, 20f) * 0.5f) else 0f
        val swayAmp = if (aimFocused) 1.4f else 3.6f
        val center = Offset(
            x = w * 0.50f + sway * swayAmp + deviceSwayX + recoil * (if (aimFocused) 2f else 5f),
            y = h * (if (aimFocused) 0.49f else 0.54f) + kickBack + reloadDrop + switchDrop + crouchDrop +
                deviceSwayY + kotlin.math.abs(sway) * (if (aimFocused) 1.0f else 2.6f)
        )

        // Two-handed tactical gloved forearms rising from bottom-center (never blocking center target)
        val gloveDark = Color(0xFF14171A)
        val gloveMid = Color(0xFF282E34)
        val gloveArmor = Color(0xFF394149)
        val skinTone = Color(0xFFC27B58)
        val goldStitch = Color(0xFFD4A23A).copy(alpha = 0.45f)

        // Left support forearm & cupped palm wrapping under the grip
        val leftForearm = Path().apply {
            moveTo(center.x - w * 0.20f, h * 1.05f)
            lineTo(center.x - w * 0.10f, center.y + h * 0.10f)
            lineTo(center.x - w * 0.01f, center.y + h * 0.14f)
            lineTo(center.x - w * 0.04f, h * 1.05f)
            close()
        }
        drawPath(
            path = leftForearm,
            brush = Brush.linearGradient(
                listOf(gloveArmor, gloveMid, gloveDark),
                start = Offset(center.x - w * 0.12f, center.y),
                end = Offset(center.x - w * 0.16f, h)
            )
        )
        drawPath(path = leftForearm, color = Color(0xFF0A0D10), style = Stroke(width = 2.2f))
        // Left exposed tactical thumb peeking along the side of frame
        drawOval(
            color = skinTone,
            topLeft = Offset(center.x - w * 0.085f, center.y + h * 0.05f),
            size = androidx.compose.ui.geometry.Size(w * 0.055f, h * 0.105f)
        )
        // Left knuckle armor pad
        drawRoundRect(
            color = gloveArmor,
            topLeft = Offset(center.x - w * 0.092f, center.y + h * 0.14f),
            size = androidx.compose.ui.geometry.Size(w * 0.085f, h * 0.075f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
        )
        drawLine(
            color = goldStitch,
            start = Offset(center.x - w * 0.13f, h * 0.88f),
            end = Offset(center.x - w * 0.07f, center.y + h * 0.24f),
            strokeWidth = 1.6f
        )

        // Right firing forearm & grip hand
        val rightForearm = Path().apply {
            moveTo(center.x + w * 0.26f, h * 1.05f)
            lineTo(center.x + w * 0.13f, center.y + h * 0.09f)
            lineTo(center.x + w * 0.02f, center.y + h * 0.14f)
            lineTo(center.x + w * 0.05f, h * 1.05f)
            close()
        }
        drawPath(
            path = rightForearm,
            brush = Brush.linearGradient(
                listOf(gloveArmor, gloveMid, gloveDark),
                start = Offset(center.x + w * 0.12f, center.y),
                end = Offset(center.x + w * 0.18f, h)
            )
        )
        drawPath(path = rightForearm, color = Color(0xFF0A0D10), style = Stroke(width = 2.2f))
        // Right armored knuckle ridge & thumb tip
        drawOval(
            color = skinTone.copy(alpha = 0.9f),
            topLeft = Offset(center.x + w * 0.03f, center.y + h * 0.06f),
            size = androidx.compose.ui.geometry.Size(w * 0.042f, h * 0.082f)
        )
        drawRoundRect(
            color = gloveArmor,
            topLeft = Offset(center.x + w * 0.015f, center.y + h * 0.16f),
            size = androidx.compose.ui.geometry.Size(w * 0.105f, h * 0.088f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
        )
        drawLine(
            color = goldStitch,
            start = Offset(center.x + w * 0.15f, h * 0.90f),
            end = Offset(center.x + w * 0.08f, center.y + h * 0.25f),
            strokeWidth = 1.6f
        )

        // Point weapon forward straight toward center crosshair (-90° yaw slightly tilted for 3D depth)
        val adsYaw = if (aimFocused) -91.5 else -102.0
        val adsPitch = if (aimFocused) 7.5 else 11.5
        val yawRad = Math.toRadians((adsYaw - recoil * (if (aimFocused) 2.5 else 4.5) + (if (boltCycling) 9.0 else 0.0))).toFloat()
        val pitchRad = Math.toRadians((adsPitch + recoil * 15.0 * weapon.recoilKick + if (reloading) -26.0 else 0.0 + switchProgress * -18.0)).toFloat()
        val rollRad = Math.toRadians((if (reloading) -22.0 else 0.0) + boltTilt - recoil * 3.5 + (tiltRollDeg.coerceIn(-18f, 18f) * 0.25f)).toFloat()
        val scaleBase = if (aimFocused) 4.15f else 3.85f
        val scale = (scaleBase / mesh.boundingRadius).coerceIn(2.6f, 4.55f)

        val muzzleScreen = drawWeaponMesh3D(
            mesh = mesh,
            yawRad = yawRad,
            pitchRad = pitchRad,
            rollRad = rollRad,
            scaleFactor = scale,
            center = center,
            accentGlow = if (muzzleFlash) 1.6f else 0.45f,
            cameraDist = 3.7f
        )

        // Glowing green tritium rear iron-sight dots matching reference FPS weapon
        if (!reloading && !boltCycling) {
            val sightY = center.y - h * 0.125f - recoil * h * 0.05f
            val sightSpread = w * 0.024f
            val tritiumGreen = Color(0xFF39FF5A)
            listOf(center.x - sightSpread, center.x + sightSpread).forEach { sx ->
                drawCircle(color = tritiumGreen.copy(alpha = 0.35f), radius = 6.5f, center = Offset(sx, sightY))
                drawCircle(color = tritiumGreen, radius = 3.1f, center = Offset(sx, sightY))
            }
            // Front center post dot aligned toward crosshair
            drawCircle(
                color = tritiumGreen.copy(alpha = 0.85f),
                radius = 2.0f,
                center = Offset(center.x, sightY - h * 0.055f)
            )
        }

        // Ejecting brass shell casing animation on every shot
        if (shellProgress > 0.01f && shellProgress < 0.99f && !reloading) {
            val t = shellProgress
            val ex = center.x + w * 0.06f + t * w * 0.34f
            val ey = center.y - h * 0.08f - (sin(t * Math.PI).toFloat() * h * 0.28f) + t * t * h * 0.24f
            val casingLen = 18f
            val angle = t * 14f
            val dx = cos(angle) * casingLen * 0.5f
            val dy = sin(angle) * casingLen * 0.5f
            drawLine(
                color = Color(0xFFD9A640),
                start = Offset(ex - dx, ey - dy),
                end = Offset(ex + dx, ey + dy),
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFFFE08A),
                start = Offset(ex - dx * 0.5f, ey - dy * 0.5f),
                end = Offset(ex + dx * 0.3f, ey + dy * 0.3f),
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
        }

        // Starburst muzzle flash + metallic glare bloom
        if (muzzleFlash && !reloading) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White, Color(0xFFFFD54F), weapon.accentColor.copy(alpha = 0.7f), Color.Transparent),
                    center = muzzleScreen,
                    radius = 68f
                ),
                radius = 68f,
                center = muzzleScreen
            )
            for (k in 0..5) {
                val a = k * (Math.PI / 3.0)
                val r = if (k % 2 == 0) 56f else 34f
                drawLine(
                    color = Color(0xFFFFF8E1).copy(alpha = 0.9f),
                    start = muzzleScreen,
                    end = Offset(
                        muzzleScreen.x + (cos(a) * r).toFloat(),
                        muzzleScreen.y + (sin(a) * r).toFloat()
                    ),
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
