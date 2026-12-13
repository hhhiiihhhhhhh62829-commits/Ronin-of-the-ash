package com.example.game.graphics

import android.opengl.GLES30
import com.example.game.math.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-allocation pooled GPU particle system (960 particles) supporting:
 * - Drifting moonlit sakura petals + chapter-adaptive ambient ash/rain/cinders
 * - Blinding golden-white deflect spark bursts
 * - Ground dust bursts on heavy slams
 * - Smoke-bomb teleports, fiery ember waves, and dark violet lightning arcs
 */
class ParticlePool(private val capacity: Int = 960) {

    private enum class Kind {
        AMBIENT_ASH,
        SAKURA_PETAL,
        STORM_RAIN,
        LANTERN_EMBER,
        SPARK,
        CRIMSON_EMBER,
        GROUND_DUST,
        SMOKE_BOMB,
        VIOLET_LIGHTNING
    }

    private val posX = FloatArray(capacity)
    private val posY = FloatArray(capacity)
    private val posZ = FloatArray(capacity)
    private val velX = FloatArray(capacity)
    private val velY = FloatArray(capacity)
    private val velZ = FloatArray(capacity)
    private val life = FloatArray(capacity)
    private val maxLife = FloatArray(capacity)
    private val size = FloatArray(capacity)
    private val baseR = FloatArray(capacity)
    private val baseG = FloatArray(capacity)
    private val baseB = FloatArray(capacity)
    private val kind = Array(capacity) { Kind.AMBIENT_ASH }
    private val active = BooleanArray(capacity)

    private val gpuData = FloatArray(capacity * 8)
    private val gpuBuf: FloatBuffer = ByteBuffer.allocateDirect(gpuData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private var vaoId = 0
    private var vboId = 0
    private var activeCount = 0
    private var burstCursor = 520 // 0..519 reserved for ambient atmosphere, sakura petals & lantern embers
    private val rng = Random(42)

    @Volatile var currentChapter = 1
    @Volatile var petalBudget = 200

    private val lanternOffsets = arrayOf(
        Vec3(-6.2f, 1.85f, -6.2f),
        Vec3(6.2f, 1.85f, -6.2f),
        Vec3(-6.2f, 1.85f, 6.2f),
        Vec3(6.2f, 1.85f, 6.2f)
    )

    fun initGl() {
        val vaoArr = IntArray(1)
        val vboArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(1, vboArr, 0)
        vaoId = vaoArr[0]
        vboId = vboArr[0]

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, gpuData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)

        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 4 * 4)
        GLES30.glBindVertexArray(0)

        for (i in 0 until 180) {
            respawnAmbient(i, randomHeight = true)
        }
        for (i in 180 until 400) {
            respawnSakuraPetal(i, randomHeight = true)
        }
        for (i in 400 until 520) {
            respawnLanternEmber(i)
            life[i] = rng.nextFloat() * maxLife[i]
        }
    }

    fun setChapterAtmosphere(chapter: Int) {
        if (currentChapter == chapter) return
        currentChapter = chapter
        for (i in 0 until 180) {
            respawnAmbient(i, randomHeight = true)
        }
    }

    private fun respawnSakuraPetal(i: Int, randomHeight: Boolean) {
        val idxInPool = i - 180
        if (idxInPool >= petalBudget) {
            active[i] = false
            return
        }
        active[i] = true
        kind[i] = Kind.SAKURA_PETAL
        posX[i] = (rng.nextFloat() - 0.5f) * 32f
        posY[i] = if (randomHeight) 0.3f + rng.nextFloat() * 8.5f else 6.8f + rng.nextFloat() * 3.5f
        posZ[i] = (rng.nextFloat() - 0.5f) * 32f
        velX[i] = 0.72f + rng.nextFloat() * 0.65f
        velY[i] = -0.52f - rng.nextFloat() * 0.35f
        velZ[i] = (rng.nextFloat() - 0.35f) * 0.55f
        maxLife[i] = 8.0f + rng.nextFloat() * 5.0f
        life[i] = maxLife[i]
        size[i] = 15f + rng.nextFloat() * 11f
        if (i % 3 == 0) {
            baseR[i] = 1.0f; baseG[i] = 0.84f; baseB[i] = 0.90f
        } else {
            baseR[i] = 0.98f; baseG[i] = 0.62f; baseB[i] = 0.76f
        }
    }

    private fun respawnAmbient(i: Int, randomHeight: Boolean) {
        active[i] = true
        posX[i] = (rng.nextFloat() - 0.5f) * 28f
        posY[i] = if (randomHeight) rng.nextFloat() * 8.5f else 7.0f + rng.nextFloat() * 3.0f
        posZ[i] = (rng.nextFloat() - 0.5f) * 28f

        when (currentChapter) {
            2 -> {
                kind[i] = Kind.STORM_RAIN
                velX[i] = -2.2f + (rng.nextFloat() - 0.5f) * 0.6f
                velY[i] = -16.5f - rng.nextFloat() * 5.0f
                velZ[i] = 1.4f
                maxLife[i] = 0.85f
                life[i] = maxLife[i]
                size[i] = 10f + rng.nextFloat() * 5f
                baseR[i] = 0.62f; baseG[i] = 0.78f; baseB[i] = 0.96f
            }
            3 -> {
                kind[i] = Kind.AMBIENT_ASH
                posY[i] = if (randomHeight) rng.nextFloat() * 7.5f else 0.1f + rng.nextFloat() * 1.2f
                velX[i] = 0.9f + rng.nextFloat() * 0.8f
                velY[i] = 1.1f + rng.nextFloat() * 1.2f
                velZ[i] = (rng.nextFloat() - 0.5f) * 0.7f
                maxLife[i] = 4.2f + rng.nextFloat() * 3.0f
                life[i] = maxLife[i]
                size[i] = 11f + rng.nextFloat() * 9f
                baseR[i] = 1.0f; baseG[i] = 0.44f; baseB[i] = 0.12f
            }
            4 -> {
                kind[i] = Kind.AMBIENT_ASH
                velX[i] = 0.75f + rng.nextFloat() * 0.55f
                velY[i] = -0.45f - rng.nextFloat() * 0.35f
                velZ[i] = (rng.nextFloat() - 0.4f) * 0.5f
                maxLife[i] = 6.5f + rng.nextFloat() * 4.0f
                life[i] = maxLife[i]
                size[i] = 10f + rng.nextFloat() * 8f
                if (i % 4 == 0) {
                    baseR[i] = 0.95f; baseG[i] = 0.24f; baseB[i] = 0.36f
                } else {
                    baseR[i] = 0.52f; baseG[i] = 0.56f; baseB[i] = 0.72f
                }
            }
            else -> {
                kind[i] = Kind.AMBIENT_ASH
                velX[i] = 0.55f + rng.nextFloat() * 0.45f
                velY[i] = -0.35f - rng.nextFloat() * 0.30f
                velZ[i] = (rng.nextFloat() - 0.35f) * 0.4f
                maxLife[i] = 7f + rng.nextFloat() * 5f
                life[i] = maxLife[i]
                size[i] = 9f + rng.nextFloat() * 8f
                baseR[i] = 0.72f; baseG[i] = 0.78f; baseB[i] = 0.88f
            }
        }
    }

    private fun respawnLanternEmber(i: Int) {
        val l = lanternOffsets[i % 4]
        active[i] = true
        kind[i] = Kind.LANTERN_EMBER
        posX[i] = l.x + (rng.nextFloat() - 0.5f) * 0.35f
        posY[i] = l.y + rng.nextFloat() * 0.25f
        posZ[i] = l.z + (rng.nextFloat() - 0.5f) * 0.35f
        velX[i] = (rng.nextFloat() - 0.5f) * 0.45f
        velY[i] = 0.9f + rng.nextFloat() * 0.8f
        velZ[i] = (rng.nextFloat() - 0.5f) * 0.45f
        maxLife[i] = 1.6f + rng.nextFloat() * 1.4f
        life[i] = maxLife[i]
        size[i] = 10f + rng.nextFloat() * 8f
        baseR[i] = 1.0f; baseG[i] = 0.52f; baseB[i] = 0.14f
    }

    private fun nextBurstSlot(): Int {
        val i = burstCursor
        burstCursor = if (burstCursor + 1 >= capacity) 520 else burstCursor + 1
        return i
    }

    fun emitClashSparks(origin: Vec3, count: Int, isDeflect: Boolean) {
        for (n in 0 until count) {
            val i = nextBurstSlot()
            active[i] = true
            kind[i] = Kind.SPARK
            posX[i] = origin.x + (rng.nextFloat() - 0.5f) * 0.22f
            posY[i] = origin.y + (rng.nextFloat() - 0.5f) * 0.22f
            posZ[i] = origin.z + (rng.nextFloat() - 0.5f) * 0.22f

            val theta = rng.nextFloat() * 6.283f
            val speed = (if (isDeflect) 6.5f else 3.8f) + rng.nextFloat() * 5.0f
            velX[i] = cos(theta) * speed
            velY[i] = 1.5f + rng.nextFloat() * (if (isDeflect) 5.5f else 3.0f)
            velZ[i] = sin(theta) * speed
            maxLife[i] = (if (isDeflect) 0.55f else 0.34f) + rng.nextFloat() * 0.2f
            life[i] = maxLife[i]
            size[i] = if (isDeflect) 24f + rng.nextFloat() * 14f else 14f + rng.nextFloat() * 9f
            if (isDeflect) {
                if (n % 3 == 0) {
                    baseR[i] = 1.0f; baseG[i] = 0.98f; baseB[i] = 0.88f
                } else {
                    baseR[i] = 1.0f; baseG[i] = 0.82f; baseB[i] = 0.28f
                }
            } else {
                baseR[i] = 1.0f; baseG[i] = 0.45f; baseB[i] = 0.12f
            }
        }
    }

    fun emitGroundDustBurst(origin: Vec3, count: Int) {
        for (n in 0 until count) {
            val i = nextBurstSlot()
            active[i] = true
            kind[i] = Kind.GROUND_DUST
            val theta = rng.nextFloat() * 6.283f
            val rad = 0.25f + rng.nextFloat() * 0.5f
            posX[i] = origin.x + cos(theta) * rad
            posY[i] = 0.12f + rng.nextFloat() * 0.15f
            posZ[i] = origin.z + sin(theta) * rad
            val speed = 2.6f + rng.nextFloat() * 3.2f
            velX[i] = cos(theta) * speed
            velY[i] = 0.5f + rng.nextFloat() * 1.1f
            velZ[i] = sin(theta) * speed
            maxLife[i] = 0.55f + rng.nextFloat() * 0.3f
            life[i] = maxLife[i]
            size[i] = 28f + rng.nextFloat() * 16f
            baseR[i] = 0.46f; baseG[i] = 0.49f; baseB[i] = 0.56f
        }
    }

    fun emitSmokeBombBurst(origin: Vec3, count: Int) {
        for (n in 0 until count) {
            val i = nextBurstSlot()
            active[i] = true
            kind[i] = Kind.SMOKE_BOMB
            val theta = rng.nextFloat() * 6.283f
            posX[i] = origin.x + cos(theta) * 0.4f
            posY[i] = 0.4f + rng.nextFloat() * 1.1f
            posZ[i] = origin.z + sin(theta) * 0.4f
            val speed = 1.5f + rng.nextFloat() * 2.5f
            velX[i] = cos(theta) * speed
            velY[i] = 0.8f + rng.nextFloat() * 1.6f
            velZ[i] = sin(theta) * speed
            maxLife[i] = 0.65f + rng.nextFloat() * 0.35f
            life[i] = maxLife[i]
            size[i] = 36f + rng.nextFloat() * 18f
            baseR[i] = 0.22f; baseG[i] = 0.26f; baseB[i] = 0.36f
        }
    }

    fun emitDarkLightningBurst(origin: Vec3, count: Int) {
        for (n in 0 until count) {
            val i = nextBurstSlot()
            active[i] = true
            kind[i] = Kind.VIOLET_LIGHTNING
            val theta = rng.nextFloat() * 6.283f
            posX[i] = origin.x + (rng.nextFloat() - 0.5f) * 0.5f
            posY[i] = 0.25f + rng.nextFloat() * 1.2f
            posZ[i] = origin.z + (rng.nextFloat() - 0.5f) * 0.5f
            val speed = 5.0f + rng.nextFloat() * 6.5f
            velX[i] = cos(theta) * speed
            velY[i] = 2.0f + rng.nextFloat() * 5.0f
            velZ[i] = sin(theta) * speed
            maxLife[i] = 0.45f + rng.nextFloat() * 0.25f
            life[i] = maxLife[i]
            size[i] = 22f + rng.nextFloat() * 14f
            if (n % 2 == 0) {
                baseR[i] = 0.68f; baseG[i] = 0.36f; baseB[i] = 1.0f
            } else {
                baseR[i] = 0.42f; baseG[i] = 0.82f; baseB[i] = 1.0f
            }
        }
    }

    fun emitCrimsonBurst(origin: Vec3, count: Int) {
        for (n in 0 until count) {
            val i = nextBurstSlot()
            active[i] = true
            kind[i] = Kind.CRIMSON_EMBER
            posX[i] = origin.x + (rng.nextFloat() - 0.5f) * 0.8f
            posY[i] = origin.y + rng.nextFloat() * 1.1f
            posZ[i] = origin.z + (rng.nextFloat() - 0.5f) * 0.8f
            val theta = rng.nextFloat() * 6.283f
            val speed = 2.2f + rng.nextFloat() * 4.0f
            velX[i] = cos(theta) * speed
            velY[i] = 0.6f + rng.nextFloat() * 2.4f
            velZ[i] = sin(theta) * speed
            maxLife[i] = 0.55f + rng.nextFloat() * 0.35f
            life[i] = maxLife[i]
            size[i] = 20f + rng.nextFloat() * 10f
            baseR[i] = 1.0f; baseG[i] = 0.22f; baseB[i] = 0.12f
        }
    }

    fun emitCyanGoldLightning(origin: Vec3, count: Int) {
        for (n in 0 until count) {
            val i = nextBurstSlot()
            active[i] = true
            kind[i] = Kind.VIOLET_LIGHTNING
            val theta = rng.nextFloat() * 6.283f
            posX[i] = origin.x + (rng.nextFloat() - 0.5f) * 0.45f
            posY[i] = origin.y + 0.5f + rng.nextFloat() * 1.1f
            posZ[i] = origin.z + (rng.nextFloat() - 0.5f) * 0.45f
            val speed = 5.5f + rng.nextFloat() * 7.0f
            velX[i] = cos(theta) * speed
            velY[i] = 1.5f + rng.nextFloat() * 4.5f
            velZ[i] = sin(theta) * speed
            maxLife[i] = 0.42f + rng.nextFloat() * 0.25f
            life[i] = maxLife[i]
            size[i] = 22f + rng.nextFloat() * 14f
            if (n % 3 == 0) {
                baseR[i] = 1.0f; baseG[i] = 0.88f; baseB[i] = 0.32f
            } else {
                baseR[i] = 0.25f; baseG[i] = 0.88f; baseB[i] = 1.0f
            }
        }
    }

    fun emitIronLotusShockwave(origin: Vec3, count: Int) {
        for (n in 0 until count) {
            val i = nextBurstSlot()
            active[i] = true
            kind[i] = Kind.SPARK
            val theta = (n.toFloat() / count.coerceAtLeast(1)) * 6.283f
            posX[i] = origin.x + cos(theta) * 0.65f
            posY[i] = 0.35f + rng.nextFloat() * 0.8f
            posZ[i] = origin.z + sin(theta) * 0.65f
            val speed = 8.0f + rng.nextFloat() * 3.5f
            velX[i] = cos(theta) * speed
            velY[i] = 1.2f + rng.nextFloat() * 2.0f
            velZ[i] = sin(theta) * speed
            maxLife[i] = 0.48f + rng.nextFloat() * 0.22f
            life[i] = maxLife[i]
            size[i] = 24f + rng.nextFloat() * 12f
            baseR[i] = 1.0f; baseG[i] = 0.82f; baseB[i] = 0.24f
        }
    }

    fun update(dt: Float, time: Float) {
        var count = 0
        for (i in 0 until capacity) {
            if (!active[i]) {
                if (i in 180 until 400 && (i - 180) < petalBudget) {
                    respawnSakuraPetal(i, randomHeight = true)
                }
                continue
            }
            life[i] -= dt

            when (kind[i]) {
                Kind.AMBIENT_ASH -> {
                    val swirl = sin(time * 1.3f + posZ[i] * 0.4f) * 0.35f
                    posX[i] += (velX[i] + swirl) * dt
                    posY[i] += velY[i] * dt
                    posZ[i] += (velZ[i] + cos(time * 1.1f + posX[i] * 0.3f) * 0.25f) * dt
                    val outOfBounds = if (currentChapter == 3) posY[i] > 9.5f else posY[i] < 0.04f
                    if (life[i] <= 0f || outOfBounds) respawnAmbient(i, randomHeight = false)
                }
                Kind.SAKURA_PETAL -> {
                    val flutter = sin(time * 2.4f + i * 0.7f) * 0.65f
                    val swayZ = cos(time * 1.8f + i * 0.5f) * 0.45f
                    posX[i] += (velX[i] + flutter) * dt
                    posY[i] += velY[i] * dt
                    posZ[i] += (velZ[i] + swayZ) * dt
                    if (life[i] <= 0f || posY[i] < 0.03f) respawnSakuraPetal(i, randomHeight = false)
                }
                Kind.STORM_RAIN -> {
                    posX[i] += velX[i] * dt
                    posY[i] += velY[i] * dt
                    posZ[i] += velZ[i] * dt
                    if (life[i] <= 0f || posY[i] < 0.02f) respawnAmbient(i, randomHeight = false)
                }
                Kind.LANTERN_EMBER -> {
                    posX[i] += (velX[i] + sin(time * 3f + i) * 0.35f) * dt
                    posY[i] += velY[i] * dt
                    posZ[i] += velZ[i] * dt
                    if (life[i] <= 0f) respawnLanternEmber(i)
                }
                Kind.GROUND_DUST, Kind.SMOKE_BOMB -> {
                    velX[i] *= (1f - dt * 2.8f)
                    velZ[i] *= (1f - dt * 2.8f)
                    velY[i] *= (1f - dt * 1.8f)
                    posX[i] += velX[i] * dt
                    posY[i] += velY[i] * dt
                    posZ[i] += velZ[i] * dt
                    if (life[i] <= 0f) {
                        active[i] = false; continue
                    }
                }
                Kind.SPARK, Kind.CRIMSON_EMBER, Kind.VIOLET_LIGHTNING -> {
                    velY[i] -= 12.5f * dt
                    posX[i] += velX[i] * dt
                    posY[i] += velY[i] * dt
                    posZ[i] += velZ[i] * dt
                    if (posY[i] < 0.03f) {
                        posY[i] = 0.03f
                        velY[i] = kotlin.math.abs(velY[i]) * 0.38f
                        velX[i] *= 0.72f
                        velZ[i] *= 0.72f
                    }
                    if (life[i] <= 0f) {
                        active[i] = false; continue
                    }
                }
            }

            val alpha = (life[i] / maxLife[i]).coerceIn(0f, 1f) * when (kind[i]) {
                Kind.AMBIENT_ASH -> 0.58f
                Kind.SAKURA_PETAL -> 0.84f
                Kind.STORM_RAIN -> 0.45f
                Kind.GROUND_DUST, Kind.SMOKE_BOMB -> 0.55f
                Kind.LANTERN_EMBER -> 0.85f
                else -> 1.0f
            }
            val off = count * 8
            gpuData[off] = posX[i]
            gpuData[off + 1] = posY[i]
            gpuData[off + 2] = posZ[i]
            gpuData[off + 3] = size[i]
            gpuData[off + 4] = baseR[i]
            gpuData[off + 5] = baseG[i]
            gpuData[off + 6] = baseB[i]
            gpuData[off + 7] = alpha
            count++
        }
        activeCount = count
    }

    fun draw() {
        if (activeCount == 0) return
        gpuBuf.clear()
        gpuBuf.put(gpuData, 0, activeCount * 8)
        gpuBuf.flip()

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, activeCount * 8 * 4, gpuBuf)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, activeCount)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
    }
}
