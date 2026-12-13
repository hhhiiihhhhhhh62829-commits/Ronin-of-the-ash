package com.example.game.graphics

import android.opengl.GLES30
import com.example.game.math.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

enum class TrailStyle {
    SILVER_WHITE,         // Mortal Katana light combos
    FIERY_AMBER,          // Heavy thrusts
    VIOLET_INK,           // Eclipse Odachi & dark shadow sweeps
    CRIMSON_PERILOUS,     // Deathblows & enemy perilous strikes
    CRIMSON_EMBER,        // Twin Crimson Blades & Crimson Blossom Slash
    CYAN_GOLD_LIGHTNING   // Lightning Reversal storm arc
}

/**
 * Dynamic 3D katana slash ribbon renderer shifting color and blend style by attack type.
 */
class BladeTrailRibbon(private val maxSamples: Int = 22) {

    private val basePts = Array(maxSamples) { Vec3() }
    private val tipPts = Array(maxSamples) { Vec3() }
    private val ages = FloatArray(maxSamples)
    private val styles = Array(maxSamples) { TrailStyle.SILVER_WHITE }
    private var head = 0
    private var sampleCount = 0

    private val gpuData = FloatArray(maxSamples * 2 * 7)
    private val gpuBuf: FloatBuffer = ByteBuffer.allocateDirect(gpuData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private var vaoId = 0
    private var vboId = 0

    fun initGl() {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, gpuData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)

        val stride = 7 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glBindVertexArray(0)
    }

    fun pushSample(base: Vec3, tip: Vec3, style: TrailStyle) {
        head = (head + 1) % maxSamples
        basePts[head].set(base)
        tipPts[head].set(tip)
        ages[head] = 0.26f
        styles[head] = style
        if (sampleCount < maxSamples) sampleCount++
    }

    fun update(dt: Float) {
        var alive = 0
        for (i in 0 until maxSamples) {
            if (ages[i] > 0f) {
                ages[i] -= dt
                if (ages[i] > 0f) alive++
            }
        }
        if (alive == 0) sampleCount = 0
    }

    fun draw() {
        if (sampleCount < 2) return
        val latestStyle = styles[head]

        // Violet-black ink trail uses alpha blending so dark ink reads starkly against moonlight;
        // luminous trails use additive glow.
        if (latestStyle == TrailStyle.VIOLET_INK) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        }

        var vertCount = 0
        for (step in 0 until sampleCount) {
            val idx = (head - step + maxSamples) % maxSamples
            val a = (ages[idx] / 0.26f).coerceIn(0f, 1f)
            if (a <= 0.01f) break
            val b = basePts[idx]
            val t = tipPts[idx]

            var br = 0.85f; var bg = 0.92f; var bb = 1.0f
            var tr = 0.95f; var tg = 0.98f; var tb = 1.0f

            when (styles[idx]) {
                TrailStyle.SILVER_WHITE -> {
                    br = 0.72f; bg = 0.82f; bb = 0.98f
                    tr = 0.96f; tg = 0.99f; tb = 1.0f
                }
                TrailStyle.FIERY_AMBER -> {
                    br = 0.85f; bg = 0.28f; bb = 0.04f
                    tr = 1.0f; tg = 0.68f; tb = 0.14f
                }
                TrailStyle.VIOLET_INK -> {
                    // Inner blade edge violet glow transitioning to deep ink-black outer wake
                    br = 0.52f; bg = 0.14f; bb = 0.78f
                    tr = 0.06f; tg = 0.02f; tb = 0.12f
                }
                TrailStyle.CRIMSON_PERILOUS -> {
                    br = 0.65f; bg = 0.04f; bb = 0.06f
                    tr = 1.0f; tg = 0.20f; tb = 0.16f
                }
                TrailStyle.CRIMSON_EMBER -> {
                    br = 0.72f; bg = 0.08f; bb = 0.05f
                    tr = 1.0f; tg = 0.42f; tb = 0.16f
                }
                TrailStyle.CYAN_GOLD_LIGHTNING -> {
                    br = 0.18f; bg = 0.85f; bb = 1.0f
                    tr = 1.0f; tg = 0.92f; tb = 0.48f
                }
            }

            val off0 = vertCount * 7
            gpuData[off0] = b.x; gpuData[off0 + 1] = b.y; gpuData[off0 + 2] = b.z
            gpuData[off0 + 3] = br; gpuData[off0 + 4] = bg; gpuData[off0 + 5] = bb
            gpuData[off0 + 6] = a * (if (styles[idx] == TrailStyle.VIOLET_INK) 0.78f else 0.22f)
            vertCount++

            val off1 = vertCount * 7
            gpuData[off1] = t.x; gpuData[off1 + 1] = t.y; gpuData[off1 + 2] = t.z
            gpuData[off1 + 3] = tr; gpuData[off1 + 4] = tg; gpuData[off1 + 5] = tb
            gpuData[off1 + 6] = a * 0.92f
            vertCount++
        }
        if (vertCount < 4) return

        gpuBuf.clear()
        gpuBuf.put(gpuData, 0, vertCount * 7)
        gpuBuf.flip()

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vertCount * 7 * 4, gpuBuf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, vertCount)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
    }
}
