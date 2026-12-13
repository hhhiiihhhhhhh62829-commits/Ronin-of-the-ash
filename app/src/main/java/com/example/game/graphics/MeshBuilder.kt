package com.example.game.graphics

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interleaved vertex layout:
 * px, py, pz (3) | nx, ny, nz (3) | u, v (2) | materialId (1) => 9 floats (36 bytes) per vertex.
 */
object MaterialId {
    const val WET_STONE = 0f
    const val TORII_LACQUER = 1f
    const val LANTERN_STONE = 2f
    const val PINE_TRUNK = 3f
    const val PINE_FOLIAGE = 4f
    const val BAMBOO_CULM = 5f
    const val RONIN_ARMOR = 6f
    const val STRAW_KASA = 7f
    const val CRIMSON_CLOTH = 8f
    const val KATANA_STEEL = 9f
    const val ENEMY_ARMOR = 10f
    const val GOLD_CREST = 11f
    const val EMISSIVE_FLAME = 12f
    const val MOON_DISC = 13f
    const val MOUNTAIN_ROCK = 14f
    const val SKIN_IRON_MASK = 15f
    const val EMISSIVE_FIRE_WAVE = 16f
    const val EMISSIVE_LIGHTNING = 17f
    const val EMISSIVE_CYAN_LIGHTNING = 18f
    const val EMISSIVE_IRON_LOTUS = 19f
    const val NINJA_EYE_GLOW = 20f
    const val SAKURA_BLOSSOM = 21f
}

class GpuMesh(
    val vaoId: Int,
    val vboId: Int,
    val eboId: Int,
    val indexCount: Int,
    val isDynamic: Boolean = false
) {
    fun draw() {
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun updateVertices(vertices: FloatArray, vertexBuffer: FloatBuffer) {
        vertexBuffer.clear()
        vertexBuffer.put(vertices)
        vertexBuffer.flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vertices.size * 4, vertexBuffer)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(2, intArrayOf(vboId, eboId), 0)
    }
}

class MeshDataBuilder {
    private val vertices = ArrayList<Float>(4096)
    private val indices = ArrayList<Short>(4096)

    val vertexCount: Int get() = vertices.size / 9

    fun addVertex(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        materialId: Float
    ): Short {
        val idx = vertexCount.toShort()
        vertices.add(px); vertices.add(py); vertices.add(pz)
        vertices.add(nx); vertices.add(ny); vertices.add(nz)
        vertices.add(u); vertices.add(v)
        vertices.add(materialId)
        return idx
    }

    fun addTriangle(a: Short, b: Short, c: Short) {
        indices.add(a); indices.add(b); indices.add(c)
    }

    fun addQuad(a: Short, b: Short, c: Short, d: Short) {
        indices.add(a); indices.add(b); indices.add(c)
        indices.add(a); indices.add(c); indices.add(d)
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        hx: Float, hy: Float, hz: Float,
        mat: Float
    ) {
        val faces = arrayOf(
            // +Z
            floatArrayOf(0f, 0f, 1f, -hx, -hy, hz, hx, -hy, hz, hx, hy, hz, -hx, hy, hz),
            // -Z
            floatArrayOf(0f, 0f, -1f, hx, -hy, -hz, -hx, -hy, -hz, -hx, hy, -hz, hx, hy, -hz),
            // +X
            floatArrayOf(1f, 0f, 0f, hx, -hy, hz, hx, -hy, -hz, hx, hy, -hz, hx, hy, hz),
            // -X
            floatArrayOf(-1f, 0f, 0f, -hx, -hy, -hz, -hx, -hy, hz, -hx, hy, hz, -hx, hy, -hz),
            // +Y
            floatArrayOf(0f, 1f, 0f, -hx, hy, hz, hx, hy, hz, hx, hy, -hz, -hx, hy, -hz),
            // -Y
            floatArrayOf(0f, -1f, 0f, -hx, -hy, -hz, hx, -hy, -hz, hx, -hy, hz, -hx, -hy, hz)
        )
        for (f in faces) {
            val nx = f[0]; val ny = f[1]; val nz = f[2]
            val a = addVertex(cx + f[3], cy + f[4], cz + f[5], nx, ny, nz, 0f, 0f, mat)
            val b = addVertex(cx + f[6], cy + f[7], cz + f[8], nx, ny, nz, 1f, 0f, mat)
            val c = addVertex(cx + f[9], cy + f[10], cz + f[11], nx, ny, nz, 1f, 1f, mat)
            val d = addVertex(cx + f[12], cy + f[13], cz + f[14], nx, ny, nz, 0f, 1f, mat)
            addQuad(a, b, c, d)
        }
    }

    /**
     * Adds a vertical cylinder or tapered frustum from y0 to y1.
     */
    fun addCylinder(
        cx: Float, cz: Float,
        y0: Float, y1: Float,
        rBottom: Float, rTop: Float,
        segments: Int,
        mat: Float,
        capTop: Boolean = true,
        capBottom: Boolean = true,
        offsetXTop: Float = 0f,
        offsetZTop: Float = 0f
    ) {
        val dy = y1 - y0
        val dr = rBottom - rTop
        val slopeLen = sqrt(dy * dy + dr * dr).coerceAtLeast(1e-4f)
        val nySlope = dr / slopeLen
        val nrSlope = dy / slopeLen

        val ringStart = vertexCount
        for (i in 0..segments) {
            val u = i.toFloat() / segments
            val theta = (u * 2.0 * PI).toFloat()
            val cosT = cos(theta)
            val sinT = sin(theta)
            val nx = cosT * nrSlope
            val nz = sinT * nrSlope
            addVertex(cx + cosT * rBottom, y0, cz + sinT * rBottom, nx, nySlope, nz, u, 0f, mat)
            addVertex(
                cx + offsetXTop + cosT * rTop,
                y1,
                cz + offsetZTop + sinT * rTop,
                nx,
                nySlope,
                nz,
                u,
                1f,
                mat
            )
        }
        for (i in 0 until segments) {
            val b0 = (ringStart + i * 2).toShort()
            val t0 = (ringStart + i * 2 + 1).toShort()
            val b1 = (ringStart + (i + 1) * 2).toShort()
            val t1 = (ringStart + (i + 1) * 2 + 1).toShort()
            addQuad(b0, b1, t1, t0)
        }

        if (capTop && rTop > 1e-4f) {
            val center = addVertex(cx + offsetXTop, y1, cz + offsetZTop, 0f, 1f, 0f, 0.5f, 0.5f, mat)
            val capStart = vertexCount
            for (i in 0..segments) {
                val theta = (i.toFloat() / segments * 2.0 * PI).toFloat()
                val cosT = cos(theta)
                val sinT = sin(theta)
                addVertex(
                    cx + offsetXTop + cosT * rTop,
                    y1,
                    cz + offsetZTop + sinT * rTop,
                    0f, 1f, 0f,
                    0.5f + cosT * 0.5f,
                    0.5f + sinT * 0.5f,
                    mat
                )
            }
            for (i in 0 until segments) {
                addTriangle(center, (capStart + i + 1).toShort(), (capStart + i).toShort())
            }
        }

        if (capBottom && rBottom > 1e-4f) {
            val center = addVertex(cx, y0, cz, 0f, -1f, 0f, 0.5f, 0.5f, mat)
            val capStart = vertexCount
            for (i in 0..segments) {
                val theta = (i.toFloat() / segments * 2.0 * PI).toFloat()
                val cosT = cos(theta)
                val sinT = sin(theta)
                addVertex(
                    cx + cosT * rBottom,
                    y0,
                    cz + sinT * rBottom,
                    0f, -1f, 0f,
                    0.5f + cosT * 0.5f,
                    0.5f + sinT * 0.5f,
                    mat
                )
            }
            for (i in 0 until segments) {
                addTriangle(center, (capStart + i).toShort(), (capStart + i + 1).toShort())
            }
        }
    }

    fun addSphere(
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        stacks: Int, slices: Int,
        mat: Float
    ) {
        val base = vertexCount
        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = (v * PI).toFloat()
            val sinP = sin(phi)
            val cosP = cos(phi)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = (u * 2.0 * PI).toFloat()
                val cosT = cos(theta)
                val sinT = sin(theta)
                val nx = sinP * cosT
                val ny = cosP
                val nz = sinP * sinT
                addVertex(
                    cx + nx * rx, cy + ny * ry, cz + nz * rz,
                    nx, ny, nz, u, v, mat
                )
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (base + i * stride + j).toShort()
                val b = (base + (i + 1) * stride + j).toShort()
                val c = (base + (i + 1) * stride + (j + 1)).toShort()
                val d = (base + i * stride + (j + 1)).toShort()
                addQuad(a, b, c, d)
            }
        }
    }

    fun build(isDynamic: Boolean = false): GpuMesh {
        val vArr = FloatArray(vertices.size) { vertices[it] }
        val iArr = ShortArray(indices.size) { indices[it] }

        val vBuf = ByteBuffer.allocateDirect(vArr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        vBuf.put(vArr)
        vBuf.flip()

        val iBuf = ByteBuffer.allocateDirect(iArr.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
        iBuf.put(iArr)
        iBuf.flip()

        val vaoArr = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(2, bufs, 0)

        val vao = vaoArr[0]
        val vbo = bufs[0]
        val ebo = bufs[1]

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            vArr.size * 4,
            vBuf,
            if (isDynamic) GLES30.GL_DYNAMIC_DRAW else GLES30.GL_STATIC_DRAW
        )

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, iArr.size * 2, iBuf, GLES30.GL_STATIC_DRAW)

        val stride = 9 * 4
        // aPosition (loc 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        // aNormal (loc 1)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        // aTexCoord (loc 2)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        // aMaterialId (loc 3)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 8 * 4)

        GLES30.glBindVertexArray(0)
        return GpuMesh(vao, vbo, ebo, iArr.size, isDynamic)
    }
}

object ShrineMeshes {

    fun createArenaFloor(radius: Float = 20f): GpuMesh {
        val b = MeshDataBuilder()
        val rings = 16
        val slices = 48
        val center = b.addVertex(0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.5f, MaterialId.WET_STONE)
        val firstRing = b.vertexCount
        for (r in 1..rings) {
            val frac = r.toFloat() / rings
            val rad = radius * frac
            for (s in 0..slices) {
                val theta = (s.toFloat() / slices * 2.0 * PI).toFloat()
                val x = cos(theta) * rad
                val z = sin(theta) * rad
                b.addVertex(
                    x, 0f, z,
                    0f, 1f, 0f,
                    x * 0.16f + 0.5f,
                    z * 0.16f + 0.5f,
                    MaterialId.WET_STONE
                )
            }
        }
        val stride = slices + 1
        for (s in 0 until slices) {
            b.addTriangle(center, (firstRing + s + 1).toShort(), (firstRing + s).toShort())
        }
        for (r in 0 until rings - 1) {
            for (s in 0 until slices) {
                val a = (firstRing + r * stride + s).toShort()
                val c = (firstRing + (r + 1) * stride + s).toShort()
                val d = (firstRing + (r + 1) * stride + s + 1).toShort()
                val e = (firstRing + r * stride + s + 1).toShort()
                b.addQuad(a, e, d, c)
            }
        }
        // Subtle perimeter stone curb ring
        b.addCylinder(0f, 0f, -0.35f, 0.14f, radius + 0.8f, radius + 0.5f, 48, MaterialId.LANTERN_STONE)
        return b.build()
    }

    fun createToriiGate(): GpuMesh {
        val b = MeshDataBuilder()
        val halfSpan = 2.6f
        val pillarH = 4.9f
        // Stone bases (Kamebara)
        b.addCylinder(-halfSpan, 0f, 0f, 0.65f, 0.48f, 0.36f, 12, MaterialId.LANTERN_STONE)
        b.addCylinder(halfSpan, 0f, 0f, 0.65f, 0.48f, 0.36f, 12, MaterialId.LANTERN_STONE)
        // Main lacquered pillars (Hashira) with slight inward tilt
        b.addCylinder(-halfSpan, 0f, 0.6f, pillarH, 0.31f, 0.25f, 14, MaterialId.TORII_LACQUER, offsetXTop = 0.15f)
        b.addCylinder(halfSpan, 0f, 0.6f, pillarH, 0.31f, 0.25f, 14, MaterialId.TORII_LACQUER, offsetXTop = -0.15f)
        // Lower crossbeam (Nuki)
        b.addBox(0f, 3.85f, 0f, halfSpan + 0.72f, 0.16f, 0.18f, MaterialId.TORII_LACQUER)
        // Central tablet (Gakuzuka)
        b.addBox(0f, 4.35f, 0f, 0.28f, 0.44f, 0.14f, MaterialId.LANTERN_STONE)
        // Upper lintel (Shimaki)
        b.addBox(0f, 4.82f, 0f, halfSpan + 1.05f, 0.20f, 0.24f, MaterialId.TORII_LACQUER)
        // Curved Kasagi roof cap in segmented upturned wings
        val segs = 10
        val totalW = (halfSpan + 1.45f) * 2f
        for (i in 0 until segs) {
            val t = (i + 0.5f) / segs * 2f - 1f // -1..1
            val x = t * (totalW * 0.5f)
            val curveY = 5.10f + (t * t) * 0.34f
            b.addBox(x, curveY, 0f, totalW / (segs * 1.85f), 0.14f, 0.32f, MaterialId.LANTERN_STONE)
        }
        return b.build()
    }

    fun createStoneLantern(): GpuMesh {
        val b = MeshDataBuilder()
        // Pedestal (Kiso)
        b.addCylinder(0f, 0f, 0f, 0.35f, 0.52f, 0.38f, 6, MaterialId.LANTERN_STONE)
        // Post (Sao)
        b.addCylinder(0f, 0f, 0.35f, 1.35f, 0.20f, 0.17f, 6, MaterialId.LANTERN_STONE)
        // Middle platform (Chudai)
        b.addCylinder(0f, 0f, 1.35f, 1.56f, 0.22f, 0.42f, 6, MaterialId.LANTERN_STONE)
        // Firebox corner struts (Hibukuro)
        val r = 0.26f
        for (i in 0 until 4) {
            val ang = (i * PI * 0.5 + PI * 0.25).toFloat()
            b.addBox(cos(ang) * r, 1.84f, sin(ang) * r, 0.055f, 0.28f, 0.055f, MaterialId.LANTERN_STONE)
        }
        // Glowing Flame Core inside firebox
        b.addSphere(0f, 1.84f, 0f, 0.13f, 0.17f, 0.13f, 8, 10, MaterialId.EMISSIVE_FLAME)
        // Pagoda roof (Kasa)
        b.addCylinder(0f, 0f, 2.10f, 2.48f, 0.56f, 0.12f, 6, MaterialId.LANTERN_STONE)
        // Lotus jewel finial (Hoju)
        b.addSphere(0f, 2.60f, 0f, 0.11f, 0.15f, 0.11f, 6, 8, MaterialId.LANTERN_STONE)
        return b.build()
    }

    fun createPineTree(): GpuMesh {
        val b = MeshDataBuilder()
        // Gnarled segmented trunk
        b.addCylinder(0f, 0f, 0f, 2.4f, 0.42f, 0.28f, 8, MaterialId.PINE_TRUNK, offsetXTop = 0.35f, offsetZTop = 0.15f)
        b.addCylinder(0.35f, 0.15f, 2.35f, 4.9f, 0.28f, 0.15f, 8, MaterialId.PINE_TRUNK, offsetXTop = -0.45f, offsetZTop = 0.25f)
        b.addCylinder(-0.10f, 0.40f, 4.85f, 6.8f, 0.15f, 0.06f, 7, MaterialId.PINE_TRUNK, offsetXTop = 0.20f)
        // Layered windswept pine bough clouds
        b.addCylinder(0.65f, 0.25f, 3.0f, 3.65f, 1.65f, 0.75f, 10, MaterialId.PINE_FOLIAGE)
        b.addCylinder(-0.55f, 0.45f, 4.2f, 4.95f, 1.85f, 0.85f, 10, MaterialId.PINE_FOLIAGE)
        b.addCylinder(0.25f, 0.30f, 5.4f, 6.25f, 1.55f, 0.65f, 10, MaterialId.PINE_FOLIAGE)
        b.addCylinder(0.05f, 0.35f, 6.4f, 7.25f, 1.15f, 0.25f, 9, MaterialId.PINE_FOLIAGE)
        return b.build()
    }

    fun createBambooCluster(): GpuMesh {
        val b = MeshDataBuilder()
        val offsets = arrayOf(
            floatArrayOf(-0.32f, -0.18f, 5.8f, 0.14f, 0.08f),
            floatArrayOf(0.28f, -0.22f, 6.6f, -0.12f, 0.10f),
            floatArrayOf(0.05f, 0.30f, 6.2f, 0.08f, -0.14f)
        )
        for (o in offsets) {
            val ox = o[0]; val oz = o[1]; val h = o[2]
            b.addCylinder(ox, oz, 0f, h, 0.085f, 0.055f, 7, MaterialId.BAMBOO_CULM, offsetXTop = o[3], offsetZTop = o[4])
            // Leaf sprays near upper stalks
            b.addCylinder(ox + o[3] * 0.7f, oz + o[4] * 0.7f, h * 0.62f, h * 0.75f, 0.75f, 0.15f, 7, MaterialId.PINE_FOLIAGE)
            b.addCylinder(ox + o[3], oz + o[4], h * 0.82f, h * 1.02f, 0.88f, 0.12f, 7, MaterialId.PINE_FOLIAGE)
        }
        return b.build()
    }

    fun createMountainRing(): GpuMesh {
        val b = MeshDataBuilder()
        val peaks = 28
        val innerR = 46f
        val outerR = 72f
        for (i in 0 until peaks) {
            val a0 = (i.toFloat() / peaks * 2.0 * PI).toFloat()
            val a1 = ((i + 1).toFloat() / peaks * 2.0 * PI).toFloat()
            val aMid = (a0 + a1) * 0.5f
            val h = 11f + ((i * 7) % 5) * 4.2f + (if (i % 3 == 0) 6f else 0f)
            val p0 = b.addVertex(cos(a0) * innerR, -1.5f, sin(a0) * innerR, -cos(a0), 0.35f, -sin(a0), 0f, 0f, MaterialId.MOUNTAIN_ROCK)
            val p1 = b.addVertex(cos(a1) * innerR, -1.5f, sin(a1) * innerR, -cos(a1), 0.35f, -sin(a1), 1f, 0f, MaterialId.MOUNTAIN_ROCK)
            val peak = b.addVertex(cos(aMid) * ((innerR + outerR) * 0.5f), h, sin(aMid) * ((innerR + outerR) * 0.5f), -cos(aMid), 0.45f, -sin(aMid), 0.5f, 1f, MaterialId.MOUNTAIN_ROCK)
            b.addTriangle(p0, p1, peak)
        }
        return b.build()
    }

    fun createMoonSphere(): GpuMesh {
        val b = MeshDataBuilder()
        b.addSphere(0f, 0f, 0f, 3.6f, 3.6f, 3.6f, 14, 20, MaterialId.MOON_DISC)
        return b.build()
    }

    fun createMoonBeamCone(): GpuMesh {
        val b = MeshDataBuilder()
        b.addCylinder(0f, 0f, 0f, 16f, 3.6f, 0.9f, 16, MaterialId.EMISSIVE_FLAME, capTop = false, capBottom = false)
        return b.build()
    }

    // --- Articulated Character Parts ---

    fun createTorsoMesh(isEnemy: Boolean, isBoss: Boolean = false): GpuMesh {
        val b = MeshDataBuilder()
        val armorMat = if (isEnemy) MaterialId.ENEMY_ARMOR else MaterialId.RONIN_ARMOR
        val trimMat = if (isEnemy) MaterialId.GOLD_CREST else MaterialId.CRIMSON_CLOTH
        // Lower waist & obi sash (origin at pelvis y=0, shoulders at y=0.58)
        b.addCylinder(0f, 0f, 0.0f, 0.22f, 0.17f, 0.16f, 10, trimMat)
        // Armored Do cuirass chest
        b.addCylinder(0f, 0f, 0.20f, 0.56f, 0.17f, 0.22f, 10, armorMat)
        // Chest armor shoulder yoke
        b.addBox(0f, 0.52f, 0.0f, 0.23f, 0.06f, 0.14f, armorMat)
        // Layered Kusazuri hip tassets
        b.addBox(0.16f, 0.02f, 0.0f, 0.045f, 0.16f, 0.12f, armorMat)
        b.addBox(-0.16f, 0.02f, 0.0f, 0.045f, 0.16f, 0.12f, armorMat)
        b.addBox(0f, 0.02f, -0.15f, 0.14f, 0.16f, 0.045f, armorMat)
        if (isBoss) {
            // Ornate shoulder pauldrons & chest crest
            b.addBox(0.24f, 0.53f, 0f, 0.07f, 0.09f, 0.13f, MaterialId.GOLD_CREST)
            b.addBox(-0.24f, 0.53f, 0f, 0.07f, 0.09f, 0.13f, MaterialId.GOLD_CREST)
        }
        return b.build()
    }

    fun createRoninHeadAndKasa(): GpuMesh {
        val b = MeshDataBuilder()
        // Neck & head with iron Menpo face mask
        b.addCylinder(0f, 0f, 0.0f, 0.12f, 0.065f, 0.06f, 8, MaterialId.SKIN_IRON_MASK)
        b.addSphere(0f, 0.18f, 0f, 0.11f, 0.13f, 0.12f, 10, 12, MaterialId.SKIN_IRON_MASK)
        // Woven straw Kasa conical hat (broad, iconic samurai silhouette)
        b.addCylinder(0f, 0f, 0.22f, 0.39f, 0.44f, 0.07f, 20, MaterialId.STRAW_KASA)
        b.addCylinder(0f, 0f, 0.39f, 0.43f, 0.07f, 0.015f, 12, MaterialId.STRAW_KASA)
        return b.build()
    }

    fun createEnemyHead(hasHorns: Boolean, isTengu: Boolean): GpuMesh {
        val b = MeshDataBuilder()
        b.addCylinder(0f, 0f, 0.0f, 0.12f, 0.065f, 0.06f, 8, MaterialId.SKIN_IRON_MASK)
        b.addSphere(0f, 0.18f, 0f, 0.115f, 0.13f, 0.12f, 10, 12, MaterialId.SKIN_IRON_MASK)
        // Kabuto helmet dome + shikoro neck guard
        b.addCylinder(0f, 0f, 0.14f, 0.29f, 0.19f, 0.13f, 12, MaterialId.ENEMY_ARMOR)
        b.addSphere(0f, 0.25f, 0f, 0.14f, 0.11f, 0.14f, 8, 12, MaterialId.ENEMY_ARMOR)
        if (hasHorns) {
            // Crescent Kuwagata golden horns
            b.addBox(-0.11f, 0.36f, 0.10f, 0.025f, 0.14f, 0.02f, MaterialId.GOLD_CREST)
            b.addBox(0.11f, 0.36f, 0.10f, 0.025f, 0.14f, 0.02f, MaterialId.GOLD_CREST)
            b.addBox(0f, 0.28f, 0.12f, 0.08f, 0.025f, 0.02f, MaterialId.GOLD_CREST)
        }
        if (isTengu) {
            // Long crimson Tengu mask nose + glowing eyes
            b.addCylinder(0f, 0.11f, 0.17f, 0.19f, 0.035f, 0.015f, 8, MaterialId.CRIMSON_CLOTH, offsetZTop = 0.13f)
        }
        return b.build()
    }

    /**
     * Shadow Ninja (Stages 1–9): sleek wrapped shinobi tunic, crimson/obsidian sash, kunai belt.
     */
    fun createShadowNinjaTorso(): GpuMesh {
        val b = MeshDataBuilder()
        b.addCylinder(0f, 0f, 0.0f, 0.21f, 0.145f, 0.14f, 10, MaterialId.CRIMSON_CLOTH)
        b.addCylinder(0f, 0f, 0.20f, 0.56f, 0.145f, 0.185f, 10, MaterialId.SKIN_IRON_MASK)
        // Diagonal shinobi chest strap + lightweight shoulder wraps
        b.addBox(0f, 0.40f, 0.02f, 0.19f, 0.045f, 0.13f, MaterialId.ENEMY_ARMOR)
        b.addBox(-0.20f, 0.52f, 0f, 0.055f, 0.045f, 0.11f, MaterialId.ENEMY_ARMOR)
        b.addBox(0.20f, 0.52f, 0f, 0.055f, 0.045f, 0.11f, MaterialId.ENEMY_ARMOR)
        return b.build()
    }

    /**
     * Shadow Ninja head: hooded shinobi cowl, dark face mask, glowing crimson/amber eyes.
     */
    fun createShadowNinjaHead(): GpuMesh {
        val b = MeshDataBuilder()
        b.addCylinder(0f, 0f, 0.0f, 0.12f, 0.06f, 0.055f, 8, MaterialId.SKIN_IRON_MASK)
        b.addSphere(0f, 0.18f, 0f, 0.115f, 0.135f, 0.125f, 10, 12, MaterialId.SKIN_IRON_MASK)
        // Hood peak & back drape
        b.addCylinder(0f, -0.02f, 0.24f, 0.34f, 0.11f, 0.03f, 8, MaterialId.ENEMY_ARMOR, offsetZTop = -0.08f)
        // Glowing crimson-amber eyes
        b.addBox(-0.042f, 0.19f, 0.115f, 0.018f, 0.008f, 0.012f, MaterialId.NINJA_EYE_GLOW)
        b.addBox(0.042f, 0.19f, 0.115f, 0.018f, 0.008f, 0.012f, MaterialId.NINJA_EYE_GLOW)
        return b.build()
    }

    /**
     * Corrupted Samurai Warlord (Stage 10 Boss): massive heavy cuirass, spiked pauldrons, cursed ember chest core.
     */
    fun createWarlordTorso(): GpuMesh {
        val b = MeshDataBuilder()
        b.addCylinder(0f, 0f, 0.0f, 0.24f, 0.19f, 0.18f, 10, MaterialId.CRIMSON_CLOTH)
        b.addCylinder(0f, 0f, 0.22f, 0.58f, 0.19f, 0.25f, 10, MaterialId.ENEMY_ARMOR)
        // Towering layered shoulder sode pauldrons + gold trim
        b.addBox(-0.27f, 0.52f, 0f, 0.085f, 0.11f, 0.15f, MaterialId.ENEMY_ARMOR)
        b.addBox(0.27f, 0.52f, 0f, 0.085f, 0.11f, 0.15f, MaterialId.ENEMY_ARMOR)
        b.addBox(-0.28f, 0.57f, 0f, 0.09f, 0.025f, 0.155f, MaterialId.GOLD_CREST)
        b.addBox(0.28f, 0.57f, 0f, 0.09f, 0.025f, 0.155f, MaterialId.GOLD_CREST)
        // Heavy kusazuri tassets & glowing cursed ember sternum core
        b.addBox(-0.18f, 0.02f, 0f, 0.055f, 0.18f, 0.14f, MaterialId.ENEMY_ARMOR)
        b.addBox(0.18f, 0.02f, 0f, 0.055f, 0.18f, 0.14f, MaterialId.ENEMY_ARMOR)
        b.addBox(0f, 0.40f, 0.22f, 0.06f, 0.09f, 0.03f, MaterialId.EMISSIVE_FIRE_WAVE)
        return b.build()
    }

    /**
     * Corrupted Samurai Warlord head: Oni Menpo mask, glowing eyes, sweeping gold kabuto horns.
     */
    fun createWarlordHead(): GpuMesh {
        val b = MeshDataBuilder()
        b.addCylinder(0f, 0f, 0.0f, 0.13f, 0.075f, 0.07f, 8, MaterialId.SKIN_IRON_MASK)
        b.addSphere(0f, 0.19f, 0f, 0.125f, 0.14f, 0.13f, 10, 12, MaterialId.SKIN_IRON_MASK)
        // Flared Shikoro kabuto helmet
        b.addCylinder(0f, 0f, 0.15f, 0.32f, 0.23f, 0.15f, 12, MaterialId.ENEMY_ARMOR)
        b.addSphere(0f, 0.27f, 0f, 0.16f, 0.12f, 0.16f, 8, 12, MaterialId.ENEMY_ARMOR)
        // Glowing Oni eyes
        b.addBox(-0.048f, 0.20f, 0.125f, 0.020f, 0.009f, 0.014f, MaterialId.NINJA_EYE_GLOW)
        b.addBox(0.048f, 0.20f, 0.125f, 0.020f, 0.009f, 0.014f, MaterialId.NINJA_EYE_GLOW)
        //Sweeping Kuwagata Demon Horns + Central Oni Crest
        b.addBox(-0.14f, 0.40f, 0.11f, 0.03f, 0.21f, 0.025f, MaterialId.GOLD_CREST)
        b.addBox(0.14f, 0.40f, 0.11f, 0.03f, 0.21f, 0.025f, MaterialId.GOLD_CREST)
        b.addBox(0f, 0.36f, 0.14f, 0.055f, 0.09f, 0.025f, MaterialId.GOLD_CREST)
        return b.build()
    }

    /**
     * Procedural Sakura Cherry-Blossom Tree fallback (used alongside or if sakura.glb is offline).
     */
    fun createSakuraTree(): GpuMesh {
        val b = MeshDataBuilder()
        // Gnarled leaning trunk + twin upper boughs
        b.addCylinder(0f, 0f, 0f, 2.2f, 0.40f, 0.26f, 8, MaterialId.PINE_TRUNK, offsetXTop = 0.45f, offsetZTop = 0.20f)
        b.addCylinder(0.45f, 0.20f, 2.15f, 4.3f, 0.26f, 0.13f, 8, MaterialId.PINE_TRUNK, offsetXTop = -0.65f, offsetZTop = 0.35f)
        b.addCylinder(0.35f, 0.18f, 2.20f, 4.1f, 0.19f, 0.10f, 7, MaterialId.PINE_TRUNK, offsetXTop = 0.85f, offsetZTop = -0.30f)
        // Lush moonlit pink sakura blossom canopy clouds
        b.addSphere(-0.25f, 4.6f, 0.45f, 1.85f, 0.95f, 1.75f, 8, 10, MaterialId.SAKURA_BLOSSOM)
        b.addSphere(1.15f, 4.1f, -0.15f, 1.55f, 0.85f, 1.55f, 8, 10, MaterialId.SAKURA_BLOSSOM)
        b.addSphere(0.15f, 5.2f, 0.10f, 1.45f, 0.80f, 1.45f, 8, 10, MaterialId.SAKURA_BLOSSOM)
        return b.build()
    }

    /**
     * Unit limb segment along +Y from 0..1, scaled dynamically by Math3D.buildLimbMatrix.
     */
    fun createLimbMesh(mat: Float): GpuMesh {
        val b = MeshDataBuilder()
        b.addCylinder(0f, 0f, 0f, 1f, 1.0f, 0.85f, 8, mat)
        b.addSphere(0f, 0.0f, 0f, 1.0f, 0.15f, 1.0f, 6, 8, mat)
        return b.build()
    }

    fun createKatanaMesh(bladeLength: Float = 1.18f, isEnemy: Boolean = false): GpuMesh {
        val b = MeshDataBuilder()
        val hiltMat = if (isEnemy) MaterialId.ENEMY_ARMOR else MaterialId.CRIMSON_CLOTH
        // Hilt (Tsuka) extending -Y slightly, blade extending +Y
        b.addCylinder(0f, 0f, -0.26f, 0.0f, 0.024f, 0.024f, 8, hiltMat)
        // Guard (Tsuba)
        b.addCylinder(0f, 0f, 0.0f, 0.025f, 0.062f, 0.062f, 12, MaterialId.GOLD_CREST)
        // Curved single-edged blade (5 segments curving gently in +Z)
        val segs = 6
        var prevZ = 0f
        for (i in 0 until segs) {
            val t0 = i.toFloat() / segs
            val t1 = (i + 1).toFloat() / segs
            val y0 = 0.025f + t0 * bladeLength
            val y1 = 0.025f + t1 * bladeLength
            val z1 = (t1 * t1) * 0.065f
            val w0 = 0.026f * (1f - t0 * 0.55f)
            val w1 = 0.026f * (1f - t1 * 0.55f)
            val a = b.addVertex(-0.008f, y0, prevZ - w0, -1f, 0f, 0f, 0f, t0, MaterialId.KATANA_STEEL)
            val c = b.addVertex(-0.008f, y0, prevZ + w0, -1f, 0f, 0f, 1f, t0, MaterialId.KATANA_STEEL)
            val d = b.addVertex(-0.008f, y1, z1 + w1, -1f, 0f, 0f, 1f, t1, MaterialId.KATANA_STEEL)
            val e = b.addVertex(-0.008f, y1, z1 - w1, -1f, 0f, 0f, 0f, t1, MaterialId.KATANA_STEEL)
            b.addQuad(a, c, d, e)

            val ra = b.addVertex(0.008f, y0, prevZ - w0, 1f, 0f, 0f, 0f, t0, MaterialId.KATANA_STEEL)
            val rc = b.addVertex(0.008f, y0, prevZ + w0, 1f, 0f, 0f, 1f, t0, MaterialId.KATANA_STEEL)
            val rd = b.addVertex(0.008f, y1, z1 + w1, 1f, 0f, 0f, 1f, t1, MaterialId.KATANA_STEEL)
            val re = b.addVertex(0.008f, y1, z1 - w1, 1f, 0f, 0f, 0f, t1, MaterialId.KATANA_STEEL)
            b.addQuad(ra, re, rd, rc)

            // Spine & cutting edge faces
            val s0 = b.addVertex(-0.008f, y0, prevZ + w0, 0f, 0f, 1f, 0f, t0, MaterialId.KATANA_STEEL)
            val s1 = b.addVertex(0.008f, y0, prevZ + w0, 0f, 0f, 1f, 1f, t0, MaterialId.KATANA_STEEL)
            val s2 = b.addVertex(0.008f, y1, z1 + w1, 0f, 0f, 1f, 1f, t1, MaterialId.KATANA_STEEL)
            val s3 = b.addVertex(-0.008f, y1, z1 + w1, 0f, 0f, 1f, 0f, t1, MaterialId.KATANA_STEEL)
            b.addQuad(s0, s1, s2, s3)

            val k0 = b.addVertex(0.008f, y0, prevZ - w0, 0f, 0f, -1f, 0f, t0, MaterialId.KATANA_STEEL)
            val k1 = b.addVertex(-0.008f, y0, prevZ - w0, 0f, 0f, -1f, 1f, t0, MaterialId.KATANA_STEEL)
            val k2 = b.addVertex(-0.008f, y1, z1 - w1, 0f, 0f, -1f, 1f, t1, MaterialId.KATANA_STEEL)
            val k3 = b.addVertex(0.008f, y1, z1 - w1, 0f, 0f, -1f, 0f, t1, MaterialId.KATANA_STEEL)
            b.addQuad(k0, k1, k2, k3)

            prevZ = z1
        }
        return b.build()
    }

    fun createShieldMesh(): GpuMesh {
        val b = MeshDataBuilder()
        // Curved feudal iron war shield / sode buckler mounted on left forearm
        b.addBox(0f, 0f, 0.08f, 0.24f, 0.34f, 0.035f, MaterialId.ENEMY_ARMOR)
        b.addBox(0f, 0f, 0.12f, 0.10f, 0.16f, 0.02f, MaterialId.GOLD_CREST)
        return b.build()
    }

    fun createNaginataMesh(): GpuMesh {
        val b = MeshDataBuilder()
        // Long wooden/lacquered polearm shaft
        b.addCylinder(0f, 0f, -0.75f, 1.05f, 0.024f, 0.022f, 8, MaterialId.TORII_LACQUER)
        b.addCylinder(0f, 0f, 1.04f, 1.10f, 0.045f, 0.045f, 10, MaterialId.GOLD_CREST)
        // Broad curved glaive blade
        val segs = 5
        var prevZ = 0f
        for (i in 0 until segs) {
            val t0 = i.toFloat() / segs
            val t1 = (i + 1).toFloat() / segs
            val y0 = 1.10f + t0 * 0.72f
            val y1 = 1.10f + t1 * 0.72f
            val z1 = (t1 * t1) * 0.11f
            val w0 = 0.044f * (1f - t0 * 0.45f)
            val w1 = 0.044f * (1f - t1 * 0.45f)
            b.addBox(0f, (y0 + y1) * 0.5f, (prevZ + z1) * 0.5f, 0.01f, (y1 - y0) * 0.52f, (w0 + w1) * 0.5f, MaterialId.KATANA_STEEL)
            prevZ = z1
        }
        return b.build()
    }

    fun createOdachiMesh(): GpuMesh {
        // Colossal cursed greatsword for Lord Akuma
        return createKatanaMesh(bladeLength = 2.05f, isEnemy = true)
    }

    fun createBurningPagodaMesh(): GpuMesh {
        val b = MeshDataBuilder()
        // Stone base dais
        b.addBox(0f, 0.5f, 0f, 3.6f, 0.5f, 3.6f, MaterialId.LANTERN_STONE)
        // 3 tiers of pagoda walls + upturned roofs + glowing ember windows
        var y = 1.0f
        for (tier in 0 until 3) {
            val w = 2.6f - tier * 0.55f
            val h = 2.4f - tier * 0.25f
            b.addBox(0f, y + h * 0.5f, 0f, w * 0.72f, h * 0.5f, w * 0.72f, MaterialId.TORII_LACQUER)
            // Glowing burning window core
            b.addBox(0f, y + h * 0.5f, w * 0.73f, w * 0.35f, h * 0.26f, 0.06f, MaterialId.EMISSIVE_FLAME)
            // Eave roof
            b.addCylinder(0f, 0f, y + h, y + h + 0.65f, w * 1.15f, w * 0.55f, 4, MaterialId.LANTERN_STONE)
            y += h + 0.55f
        }
        // Spire finial (Sorin)
        b.addCylinder(0f, 0f, y, y + 2.2f, 0.14f, 0.03f, 8, MaterialId.GOLD_CREST)
        return b.build()
    }

    fun createEclipseThroneMesh(): GpuMesh {
        val b = MeshDataBuilder()
        // Stepped obsidian dais
        b.addBox(0f, 0.25f, 0f, 3.2f, 0.25f, 2.4f, MaterialId.LANTERN_STONE)
        b.addBox(0f, 0.65f, -0.3f, 2.2f, 0.20f, 1.6f, MaterialId.LANTERN_STONE)
        // Towering horned warlord throne back
        b.addBox(0f, 2.4f, -1.1f, 1.1f, 1.7f, 0.24f, MaterialId.ENEMY_ARMOR)
        b.addBox(-0.95f, 4.3f, -1.05f, 0.18f, 0.75f, 0.18f, MaterialId.GOLD_CREST)
        b.addBox(0.95f, 4.3f, -1.05f, 0.18f, 0.75f, 0.18f, MaterialId.GOLD_CREST)
        b.addBox(0f, 2.6f, -0.92f, 0.45f, 0.95f, 0.05f, MaterialId.EMISSIVE_FIRE_WAVE)
        return b.build()
    }

    fun createFireWaveArcMesh(): GpuMesh {
        val b = MeshDataBuilder()
        val segs = 24
        val innerR = 0.85f
        val outerR = 1.25f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs * 2.0 * PI).toFloat()
            val a1 = ((i + 1).toFloat() / segs * 2.0 * PI).toFloat()
            val p0 = b.addVertex(cos(a0) * innerR, 0.08f, sin(a0) * innerR, 0f, 1f, 0f, 0f, 0f, MaterialId.EMISSIVE_FIRE_WAVE)
            val p1 = b.addVertex(cos(a0) * outerR, 0.42f, sin(a0) * outerR, 0f, 1f, 0f, 0f, 1f, MaterialId.EMISSIVE_FIRE_WAVE)
            val p2 = b.addVertex(cos(a1) * outerR, 0.42f, sin(a1) * outerR, 0f, 1f, 0f, 1f, 1f, MaterialId.EMISSIVE_FIRE_WAVE)
            val p3 = b.addVertex(cos(a1) * innerR, 0.08f, sin(a1) * innerR, 0f, 1f, 0f, 1f, 0f, MaterialId.EMISSIVE_FIRE_WAVE)
            b.addQuad(p0, p1, p2, p3)
        }
        return b.build()
    }

    fun createLightningRingMesh(): GpuMesh {
        val b = MeshDataBuilder()
        val segs = 24
        val innerR = 0.88f
        val outerR = 1.22f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs * 2.0 * PI).toFloat()
            val a1 = ((i + 1).toFloat() / segs * 2.0 * PI).toFloat()
            val p0 = b.addVertex(cos(a0) * innerR, 0.08f, sin(a0) * innerR, 0f, 1f, 0f, 0f, 0f, MaterialId.EMISSIVE_LIGHTNING)
            val p1 = b.addVertex(cos(a0) * outerR, 0.48f, sin(a0) * outerR, 0f, 1f, 0f, 0f, 1f, MaterialId.EMISSIVE_LIGHTNING)
            val p2 = b.addVertex(cos(a1) * outerR, 0.48f, sin(a1) * outerR, 0f, 1f, 0f, 1f, 1f, MaterialId.EMISSIVE_LIGHTNING)
            val p3 = b.addVertex(cos(a1) * innerR, 0.08f, sin(a1) * innerR, 0f, 1f, 0f, 1f, 0f, MaterialId.EMISSIVE_LIGHTNING)
            b.addQuad(p0, p1, p2, p3)
        }
        return b.build()
    }

    fun createLightningBoltMesh(): GpuMesh {
        val b = MeshDataBuilder()
        // Crackling cyan-gold orb core + jagged spear arc along +Z
        b.addSphere(0f, 0f, 0f, 0.24f, 0.24f, 0.52f, 8, 10, MaterialId.EMISSIVE_CYAN_LIGHTNING)
        b.addCylinder(0f, -0.55f, 0f, 0.10f, 0.08f, 0.01f, 6, MaterialId.EMISSIVE_CYAN_LIGHTNING, offsetZTop = 1.2f)
        b.addBox(0.16f, 0.08f, 0.15f, 0.03f, 0.03f, 0.55f, MaterialId.EMISSIVE_CYAN_LIGHTNING)
        b.addBox(-0.16f, -0.06f, 0.20f, 0.03f, 0.03f, 0.55f, MaterialId.EMISSIVE_CYAN_LIGHTNING)
        return b.build()
    }

    fun createIronLotusRingMesh(): GpuMesh {
        val b = MeshDataBuilder()
        val segs = 24
        val innerR = 0.84f
        val outerR = 1.18f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs * 2.0 * PI).toFloat()
            val a1 = ((i + 1).toFloat() / segs * 2.0 * PI).toFloat()
            val p0 = b.addVertex(cos(a0) * innerR, 0.08f, sin(a0) * innerR, 0f, 1f, 0f, 0f, 0f, MaterialId.EMISSIVE_IRON_LOTUS)
            val p1 = b.addVertex(cos(a0) * outerR, 0.44f, sin(a0) * outerR, 0f, 1f, 0f, 0f, 1f, MaterialId.EMISSIVE_IRON_LOTUS)
            val p2 = b.addVertex(cos(a1) * outerR, 0.44f, sin(a1) * outerR, 0f, 1f, 0f, 1f, 1f, MaterialId.EMISSIVE_IRON_LOTUS)
            val p3 = b.addVertex(cos(a1) * innerR, 0.08f, sin(a1) * innerR, 0f, 1f, 0f, 1f, 0f, MaterialId.EMISSIVE_IRON_LOTUS)
            b.addQuad(p0, p1, p2, p3)
        }
        return b.build()
    }
}
