package com.example.game.graphics

import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import com.example.game.assets.ParsedGlbModel
import com.example.game.math.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * OpenGL ES 3.0 GPU upload & rendering wrapper for external GitHub `.glb` models.
 */
class GlbGpuModel(val parsed: ParsedGlbModel) {

    private data class UploadedSubMesh(
        val vao: Int,
        val vbo: Int,
        val ebo: Int,
        val indexCount: Int,
        val textureId: Int
    )

    private val parts = ArrayList<UploadedSubMesh>(parsed.subMeshes.size)
    private val ownedTextures = ArrayList<Int>()

    // Normalized alignment parameters derived from mesh bounding box
    val autoHeightScale: Float
    val centerOffsetX: Float
    val baseOffsetY: Float
    val centerOffsetZ: Float

    init {
        val dx = (parsed.boundsMax.x - parsed.boundsMin.x).coerceAtLeast(1e-4f)
        val dy = (parsed.boundsMax.y - parsed.boundsMin.y).coerceAtLeast(1e-4f)
        val dz = (parsed.boundsMax.z - parsed.boundsMin.z).coerceAtLeast(1e-4f)
        val maxSpan = max(dx, max(dy, dz)).coerceAtLeast(1e-4f)
        autoHeightScale = 1f / maxSpan
        centerOffsetX = (parsed.boundsMin.x + parsed.boundsMax.x) * 0.5f
        baseOffsetY = parsed.boundsMin.y
        centerOffsetZ = (parsed.boundsMin.z + parsed.boundsMax.z) * 0.5f

        val decodedTexIds = IntArray(parsed.embeddedTextures.size) { 0 }
        for (i in parsed.embeddedTextures.indices) {
            val bytes = parsed.embeddedTextures[i]
            val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
            if (bmp != null) {
                val texArr = IntArray(1)
                GLES30.glGenTextures(1, texArr, 0)
                val texId = texArr[0]
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                bmp.recycle()
                decodedTexIds[i] = texId
                ownedTextures.add(texId)
            }
        }

        for (sub in parsed.subMeshes) {
            val vBuf = ByteBuffer.allocateDirect(sub.vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            vBuf.put(sub.vertices).flip()

            val iBuf = ByteBuffer.allocateDirect(sub.indices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asIntBuffer()
            iBuf.put(sub.indices).flip()

            val vaos = IntArray(1)
            val bufs = IntArray(2)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glGenBuffers(2, bufs, 0)

            val vao = vaos[0]
            val vbo = bufs[0]
            val ebo = bufs[1]

            GLES30.glBindVertexArray(vao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, sub.vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, sub.indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

            val stride = 12 * 4
            // aPosition (0), aNormal (1), aTexCoord (2), aBaseColor (3), aPackedRm (4)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, stride, 8 * 4)
            GLES30.glEnableVertexAttribArray(4)
            GLES30.glVertexAttribPointer(4, 1, GLES30.GL_FLOAT, false, stride, 11 * 4)

            GLES30.glBindVertexArray(0)

            val tex = if (sub.textureIndex in decodedTexIds.indices) decodedTexIds[sub.textureIndex] else 0
            parts.add(UploadedSubMesh(vao, vbo, ebo, sub.indices.size, tex))
        }
    }

    fun draw(uHasBaseTexLoc: Int) {
        for (p in parts) {
            if (p.textureId != 0) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, p.textureId)
                GLES30.glUniform1f(uHasBaseTexLoc, 1f)
            } else {
                GLES30.glUniform1f(uHasBaseTexLoc, 0f)
            }
            GLES30.glBindVertexArray(p.vao)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, p.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }
        GLES30.glBindVertexArray(0)
    }

    fun drawPositionOnly() {
        for (p in parts) {
            GLES30.glBindVertexArray(p.vao)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, p.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        for (p in parts) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(p.vao), 0)
            GLES30.glDeleteBuffers(2, intArrayOf(p.vbo, p.ebo), 0)
        }
        if (ownedTextures.isNotEmpty()) {
            val arr = ownedTextures.toIntArray()
            GLES30.glDeleteTextures(arr.size, arr, 0)
        }
        parts.clear()
        ownedTextures.clear()
    }
}

/**
 * GPU-instanced swaying grass field anchored cleanly at Y = 0 across the forest clearing,
 * leaving stone stepping center clean and parting dynamically around warriors.
 */
class InstancedGrassField(val maxInstances: Int = 2200) {
    private var vao = 0
    private var meshVbo = 0
    private var instVbo = 0
    private var ebo = 0
    private var indexCount = 0

    fun initGl() {
        // Cross-tuft 2-blade grass cluster geometry anchored strictly at Y = 0
        val verts = floatArrayOf(
            // Blade 1 (angled)
            -0.045f, 0.00f, 0.00f, 0.0f,
            0.045f, 0.00f, 0.00f, 0.0f,
            -0.025f, 0.34f, 0.02f, 0.5f,
            0.025f, 0.34f, 0.02f, 0.5f,
            0.000f, 0.66f, 0.06f, 1.0f,
            // Blade 2 (crossed)
            0.00f, 0.00f, -0.045f, 0.0f,
            0.00f, 0.00f, 0.045f, 0.0f,
            0.02f, 0.30f, -0.022f, 0.5f,
            0.02f, 0.30f, 0.022f, 0.5f,
            0.05f, 0.58f, 0.000f, 1.0f
        )
        val idx = shortArrayOf(
            0, 1, 2, 1, 3, 2, 2, 3, 4,
            5, 6, 7, 6, 8, 7, 7, 8, 9
        )
        indexCount = idx.size

        // Deterministic forest clearing placement around the shrine stone ring
        val instances = FloatArray(maxInstances * 4)
        var seed = 918273645L
        var written = 0
        var attempts = 0
        while (written < maxInstances && attempts < maxInstances * 8) {
            attempts++
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            val r1 = ((seed ushr 16) and 0xFFFF).toFloat() / 65535f
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            val r2 = ((seed ushr 16) and 0xFFFF).toFloat() / 65535f
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            val r3 = ((seed ushr 16) and 0xFFFF).toFloat() / 65535f

            val angle = r1 * (2.0 * PI).toFloat()
            val radius = 2.6f + sqrt(r2) * 16.5f
            val x = cos(angle) * radius
            val z = sin(angle) * radius
            // Keep stone central path somewhat clearer so stepping stones show cleanly
            if (kotlin.math.abs(x) < 2.2f && radius < 9.5f && r3 > 0.32f) continue

            val base = written * 4
            instances[base] = x
            instances[base + 1] = z
            instances[base + 2] = 0.65f + r3 * 0.75f
            instances[base + 3] = (r1 + r2) * 6.28f
            written++
        }

        val vBuf = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vBuf.put(verts).flip()

        val iBuf = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        iBuf.put(idx).flip()

        val instBuf = ByteBuffer.allocateDirect(instances.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        instBuf.put(instances).flip()

        val vaos = IntArray(1)
        val bufs = IntArray(3)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(3, bufs, 0)

        vao = vaos[0]
        meshVbo = bufs[0]
        ebo = bufs[1]
        instVbo = bufs[2]

        GLES30.glBindVertexArray(vao)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, meshVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 4 * 4, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, 4 * 4, 3 * 4)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, instances.size * 4, instBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 4 * 4, 0)
        GLES30.glVertexAttribDivisor(2, 1)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, iBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindVertexArray(0)
    }

    fun draw(instanceCount: Int) {
        val count = instanceCount.coerceIn(0, maxInstances)
        if (count <= 0 || vao == 0) return
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0, count)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            GLES30.glDeleteBuffers(3, intArrayOf(meshVbo, ebo, instVbo), 0)
            vao = 0
        }
    }
}
