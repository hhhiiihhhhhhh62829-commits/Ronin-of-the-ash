package com.example.game.math

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f
) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz
        return this
    }

    fun set(other: Vec3): Vec3 {
        x = other.x; y = other.y; z = other.z
        return this
    }

    fun copyVal(): Vec3 = Vec3(x, y, z)

    operator fun plus(o: Vec3): Vec3 = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3): Vec3 = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float): Vec3 = Vec3(x * s, y * s, z * s)

    fun addScaled(o: Vec3, s: Float): Vec3 {
        x += o.x * s
        y += o.y * s
        z += o.z * s
        return this
    }

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthSq(): Float = x * x + y * y + z * z

    fun normalize(): Vec3 {
        val len = length()
        if (len > 1e-6f) {
            val inv = 1f / len
            x *= inv; y *= inv; z *= inv
        }
        return this
    }

    fun normalized(): Vec3 = copyVal().normalize()

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun distanceTo(o: Vec3): Float {
        val dx = x - o.x
        val dy = y - o.y
        val dz = z - o.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun horizontalDistanceTo(o: Vec3): Float {
        val dx = x - o.x
        val dz = z - o.z
        return sqrt(dx * dx + dz * dz)
    }

    companion object {
        fun lerp(a: Vec3, b: Vec3, t: Float, out: Vec3 = Vec3()): Vec3 {
            val c = t.coerceIn(0f, 1f)
            out.x = a.x + (b.x - a.x) * c
            out.y = a.y + (b.y - a.y) * c
            out.z = a.z + (b.z - a.z) * c
            return out
        }
    }
}

object Math3D {
    const val DEG_TO_RAD = (PI / 180.0).toFloat()
    const val RAD_TO_DEG = (180.0 / PI).toFloat()

    fun clamp(v: Float, lo: Float, hi: Float): Float = max(lo, min(hi, v))
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * clamp(t, 0f, 1f)
    fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun normalizeAngle(angleRad: Float): Float {
        var a = angleRad
        while (a > PI.toFloat()) a -= (2.0 * PI).toFloat()
        while (a < -PI.toFloat()) a += (2.0 * PI).toFloat()
        return a
    }

    fun lerpAngle(from: Float, to: Float, t: Float): Float {
        val diff = normalizeAngle(to - from)
        return normalizeAngle(from + diff * clamp(t, 0f, 1f))
    }

    fun setIdentityM(m: FloatArray) {
        for (i in 0 until 16) m[i] = 0f
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
    }

    fun translateM(m: FloatArray, x: Float, y: Float, z: Float) {
        for (i in 0 until 4) {
            m[12 + i] += m[i] * x + m[4 + i] * y + m[8 + i] * z
        }
    }

    fun scaleM(m: FloatArray, sx: Float, sy: Float, sz: Float) {
        for (i in 0 until 4) {
            m[i] *= sx
            m[4 + i] *= sy
            m[8 + i] *= sz
        }
    }

    fun rotateAxisM(m: FloatArray, angleRad: Float, ax: Float, ay: Float, az: Float) {
        val s = sin(angleRad)
        val c = cos(angleRad)
        val len = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-6f)
        val x = ax / len; val y = ay / len; val z = az / len
        val nc = 1f - c

        val r00 = x * x * nc + c;     val r01 = x * y * nc + z * s; val r02 = x * z * nc - y * s
        val r10 = y * x * nc - z * s; val r11 = y * y * nc + c;     val r12 = y * z * nc + x * s
        val r20 = z * x * nc + y * s; val r21 = z * y * nc - x * s; val r22 = z * z * nc + c

        for (i in 0 until 4) {
            val m0 = m[i]; val m1 = m[4 + i]; val m2 = m[8 + i]
            m[i]     = m0 * r00 + m1 * r01 + m2 * r02
            m[4 + i] = m0 * r10 + m1 * r11 + m2 * r12
            m[8 + i] = m0 * r20 + m1 * r21 + m2 * r22
        }
    }

    fun multiplyVec4(m: FloatArray, v: FloatArray, out: FloatArray) {
        val x = v[0]; val y = v[1]; val z = v[2]; val w = v[3]
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12] * w
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13] * w
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14] * w
        out[3] = m[3] * x + m[7] * y + m[11] * z + m[15] * w
    }

    /**
     * Analytical 2-bone Inverse Kinematics solver (hip/shoulder -> knee/elbow -> ankle/wrist).
     * Guarantees grounded foot placement and natural joint bending toward [poleDir].
     */
    fun solveTwoBoneIK(
        root: Vec3,
        target: Vec3,
        len1: Float,
        len2: Float,
        poleDir: Vec3,
        outMid: Vec3,
        outEnd: Vec3
    ) {
        val toTarget = target - root
        val rawDist = toTarget.length()
        val maxReach = (len1 + len2) * 0.996f
        val minReach = kotlin.math.abs(len1 - len2) + 0.02f
        val dist = clamp(rawDist, minReach, maxReach)

        val dir = if (rawDist > 1e-5f) toTarget * (1f / rawDist) else Vec3(0f, -1f, 0f)
        outEnd.set(root.x + dir.x * dist, root.y + dir.y * dist, root.z + dir.z * dist)

        val cosAngle = clamp(
            (len1 * len1 + dist * dist - len2 * len2) / (2f * len1 * dist),
            -1f,
            1f
        )
        val angle = acos(cosAngle)

        val proj = poleDir - dir * poleDir.dot(dir)
        val bendDir = if (proj.lengthSq() > 1e-6f) proj.normalized() else {
            val fallback = if (kotlin.math.abs(dir.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(0f, 0f, 1f)
            (fallback - dir * fallback.dot(dir)).normalized()
        }

        val forwardComp = cos(angle) * len1
        val bendComp = sin(angle) * len1
        outMid.set(
            root.x + dir.x * forwardComp + bendDir.x * bendComp,
            root.y + dir.y * forwardComp + bendDir.y * bendComp,
            root.z + dir.z * forwardComp + bendDir.z * bendComp
        )
    }

    /**
     * Builds a model matrix aligned from point [a] to point [b] along +Y axis.
     */
    fun buildLimbMatrix(
        a: Vec3,
        b: Vec3,
        forwardHint: Vec3,
        radiusScale: Float,
        outMat: FloatArray
    ) {
        val up = (b - a)
        val length = max(up.length(), 0.01f)
        val yAxis = up * (1f / length)
        var xAxis = forwardHint.cross(yAxis)
        if (xAxis.lengthSq() < 1e-6f) {
            xAxis = Vec3(1f, 0f, 0f).cross(yAxis)
        }
        xAxis.normalize()
        val zAxis = xAxis.cross(yAxis).normalized()

        setIdentityM(outMat)
        outMat[0] = xAxis.x * radiusScale
        outMat[1] = xAxis.y * radiusScale
        outMat[2] = xAxis.z * radiusScale
        outMat[4] = yAxis.x * length
        outMat[5] = yAxis.y * length
        outMat[6] = yAxis.z * length
        outMat[8] = zAxis.x * radiusScale
        outMat[9] = zAxis.y * radiusScale
        outMat[10] = zAxis.z * radiusScale
        outMat[12] = a.x
        outMat[13] = a.y
        outMat[14] = a.z
    }

    fun buildBasisMatrix(
        pos: Vec3,
        yawRad: Float,
        pitchRad: Float = 0f,
        rollRad: Float = 0f,
        scale: Float = 1f,
        outMat: FloatArray
    ) {
        setIdentityM(outMat)
        translateM(outMat, pos.x, pos.y, pos.z)
        rotateAxisM(outMat, yawRad, 0f, 1f, 0f)
        if (pitchRad != 0f) rotateAxisM(outMat, pitchRad, 1f, 0f, 0f)
        if (rollRad != 0f) rotateAxisM(outMat, rollRad, 0f, 0f, 1f)
        if (scale != 1f) scaleM(outMat, scale, scale, scale)
    }

    fun yawFromVector(dx: Float, dz: Float): Float = atan2(dx, dz)
}
