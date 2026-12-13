package com.example.game.graphics

import android.opengl.GLES30
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Generates a baked reflection probe cubemap at startup representing the moonlit
 * mountain shrine sky, full silver moon disc, warm horizon lantern bounce, and dark wet ground.
 * Sampled by metallic/roughness PBR shaders for crisp IBL reflections at 60fps.
 */
object EnvProbeBuilder {

    fun createMoonlitCubemap(faceSize: Int = 64): Int {
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, texId)

        val moonDir = floatArrayOf(-0.42f, 0.72f, -0.55f)
        val mLen = sqrt(moonDir[0] * moonDir[0] + moonDir[1] * moonDir[1] + moonDir[2] * moonDir[2])
        moonDir[0] /= mLen; moonDir[1] /= mLen; moonDir[2] /= mLen

        val pixels = ByteArray(faceSize * faceSize * 4)
        val buf = ByteBuffer.allocateDirect(pixels.size)

        for (face in 0 until 6) {
            var pIdx = 0
            for (y in 0 until faceSize) {
                val v = 1f - 2f * ((y + 0.5f) / faceSize)
                for (x in 0 until faceSize) {
                    val u = 2f * ((x + 0.5f) / faceSize) - 1f
                    var dx = 0f; var dy = 0f; var dz = 0f
                    when (face) {
                        0 -> { dx = 1f; dy = v; dz = -u }    // +X
                        1 -> { dx = -1f; dy = v; dz = u }    // -X
                        2 -> { dx = u; dy = 1f; dz = -v }    // +Y
                        3 -> { dx = u; dy = -1f; dz = v }    // -Y
                        4 -> { dx = u; dy = v; dz = 1f }     // +Z
                        else -> { dx = -u; dy = v; dz = -1f } // -Z
                    }
                    val invL = 1f / sqrt(dx * dx + dy * dy + dz * dz)
                    dx *= invL; dy *= invL; dz *= invL

                    // Sky / ground gradient
                    val up = dy.coerceIn(-1f, 1f)
                    var r: Float
                    var g: Float
                    var b: Float
                    if (up >= 0f) {
                        val skyT = up.pow(0.6f)
                        r = 0.06f * (1f - skyT) + 0.04f * skyT
                        g = 0.09f * (1f - skyT) + 0.08f * skyT
                        b = 0.16f * (1f - skyT) + 0.19f * skyT
                    } else {
                        val gT = (-up).coerceIn(0f, 1f)
                        r = 0.05f * (1f - gT) + 0.02f * gT
                        g = 0.06f * (1f - gT) + 0.03f * gT
                        b = 0.09f * (1f - gT) + 0.05f * gT
                    }

                    // Horizon lantern warm bounce near cardinal diagonals
                    val horiz = (1f - kotlin.math.abs(up)).pow(4.0f)
                    val lanternGlow = (max(0f, kotlin.math.abs(dx) * kotlin.math.abs(dz) * 2f)).pow(2f) * horiz
                    r += lanternGlow * 0.42f
                    g += lanternGlow * 0.19f
                    b += lanternGlow * 0.05f

                    // Full moon reflection disc + silver halo
                    val moonDot = max(0f, dx * moonDir[0] + dy * moonDir[1] + dz * moonDir[2])
                    val halo = moonDot.pow(14f) * 0.55f
                    val disc = if (moonDot > 0.985f) 1.0f else 0f
                    r += halo * 0.72f + disc * 0.95f
                    g += halo * 0.84f + disc * 0.98f
                    b += halo * 1.0f + disc * 1.0f

                    pixels[pIdx++] = (r.coerceIn(0f, 1f) * 255f).toInt().toByte()
                    pixels[pIdx++] = (g.coerceIn(0f, 1f) * 255f).toInt().toByte()
                    pixels[pIdx++] = (b.coerceIn(0f, 1f) * 255f).toInt().toByte()
                    pixels[pIdx++] = 255.toByte()
                }
            }
            buf.clear()
            buf.put(pixels)
            buf.flip()
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face,
                0,
                GLES30.GL_RGBA,
                faceSize,
                faceSize,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                buf
            )
        }

        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_CUBE_MAP)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, 0)
        return texId
    }
}
