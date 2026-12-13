package com.example.game.physics

import com.example.game.graphics.GpuMesh
import com.example.game.graphics.MaterialId
import com.example.game.graphics.MeshDataBuilder
import com.example.game.math.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time Verlet mass-spring cloth simulation for the Ronin's tattered crimson scarf/cloak.
 * Anchored to the Ronin's collar/shoulders, collides with the torso sphere, and billows
 * dramatically during sprint-dashes, jump-flips, and spinning sword slashes.
 */
class ClothSimulation(
    private val cols: Int = 7,
    private val rows: Int = 11
) {
    private val count = cols * rows
    private val pos = Array(count) { Vec3() }
    private val prevPos = Array(count) { Vec3() }
    private val normals = Array(count) { Vec3(0f, 0f, -1f) }

    // 9 floats per vertex matching PBR shader layout
    private val vertexData = FloatArray(count * 9)
    private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(vertexData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val restDx = 0.088f
    private val restDy = 0.105f
    private val restDiag = sqrt(restDx * restDx + restDy * restDy)

    // Tattered bottom hem offsets per column for rugged silhouette
    private val tatterScale = floatArrayOf(1.18f, 0.86f, 1.12f, 0.94f, 1.22f, 0.88f, 1.15f)

    var gpuMesh: GpuMesh? = null
        private set

    fun initGl(initialAnchorCenter: Vec3, initialYaw: Float) {
        val builder = MeshDataBuilder()
        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1)
            for (c in 0 until cols) {
                val u = c.toFloat() / (cols - 1)
                val xOff = (u - 0.5f) * (cols - 1) * restDx
                val yOff = -r * restDy * (if (r == rows - 1) tatterScale[c] else 1f)
                val idx = r * cols + c
                pos[idx].set(initialAnchorCenter.x + xOff, initialAnchorCenter.y + yOff, initialAnchorCenter.z - 0.14f)
                prevPos[idx].set(pos[idx])
                builder.addVertex(
                    pos[idx].x, pos[idx].y, pos[idx].z,
                    0f, 0f, -1f,
                    u, v,
                    MaterialId.CRIMSON_CLOTH
                )
            }
        }
        // Double-sided triangles? Cull disabled or add both front/back?
        // Actually we add single surface and disable backface culling when drawing cloth!
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val a = (r * cols + c).toShort()
                val b = (r * cols + c + 1).toShort()
                val d = ((r + 1) * cols + c + 1).toShort()
                val e = ((r + 1) * cols + c).toShort()
                builder.addQuad(a, e, d, b)
            }
        }
        gpuMesh = builder.build(isDynamic = true)
        resetPose(initialAnchorCenter, initialYaw)
    }

    fun resetPose(collarCenter: Vec3, yaw: Float) {
        val backX = -sin(yaw)
        val backZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = -sin(yaw)
        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1)
            for (c in 0 until cols) {
                val u = (c.toFloat() / (cols - 1)) - 0.5f
                val span = u * (0.48f + v * 0.28f)
                val backDist = 0.15f + v * 0.25f
                val idx = r * cols + c
                pos[idx].set(
                    collarCenter.x + rightX * span + backX * backDist,
                    collarCenter.y - v * 1.05f,
                    collarCenter.z + rightZ * span + backZ * backDist
                )
                prevPos[idx].set(pos[idx])
            }
        }
    }

    fun step(
        dt: Float,
        time: Float,
        collarCenter: Vec3,
        charYaw: Float,
        charVelocity: Vec3,
        torsoCollisionCenter: Vec3,
        pelvisCollisionCenter: Vec3
    ) {
        val safeDt = dt.coerceIn(0.001f, 0.033f)
        val dtSq = safeDt * safeDt

        val backX = -sin(charYaw)
        val backZ = -cos(charYaw)
        val rightX = cos(charYaw)
        val rightZ = -sin(charYaw)

        // Pin row 0 around Ronin's collar/shoulders
        for (c in 0 until cols) {
            val u = (c.toFloat() / (cols - 1)) - 0.5f
            val span = u * 0.44f
            // Wrap slightly forward at outer collar edges
            val wrapBack = 0.11f + (1f - kotlin.math.abs(u) * 1.6f) * 0.06f
            pos[c].set(
                collarCenter.x + rightX * span + backX * wrapBack,
                collarCenter.y - kotlin.math.abs(u) * 0.04f,
                collarCenter.z + rightZ * span + backZ * wrapBack
            )
            prevPos[c].set(pos[c])
        }

        // Swirling shrine wind + movement air drag
        val speedSq = charVelocity.lengthSq()
        val windX = 1.6f + sin(time * 2.1f) * 1.35f + cos(time * 4.7f) * 0.55f - charVelocity.x * (0.55f + speedSq * 0.015f)
        val windZ = 0.7f + cos(time * 1.8f) * 1.15f - charVelocity.z * (0.55f + speedSq * 0.015f)
        val liftY = (speedSq * 0.065f).coerceAtMost(4.5f) + sin(time * 3.4f) * 0.4f

        val damping = 0.965f
        for (r in 1 until rows) {
            val flutter = sin(time * 8.0f + r * 0.9f) * 0.35f
            for (c in 0 until cols) {
                val i = r * cols + c
                val cur = pos[i]
                val prv = prevPos[i]
                val vx = (cur.x - prv.x) * damping
                val vy = (cur.y - prv.y) * damping
                val vz = (cur.z - prv.z) * damping
                prv.set(cur)

                val ax = windX + flutter * rightX
                val ay = -11.5f + liftY
                val az = windZ + flutter * rightZ

                cur.x += vx + ax * dtSq
                cur.y += vy + ay * dtSq
                cur.z += vz + az * dtSq
            }
        }

        // Constraint solver (3 iterations)
        for (iter in 0 until 3) {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val i = r * cols + c
                    if (c + 1 < cols) {
                        val widthGrowth = 1f + (r.toFloat() / rows) * 0.42f
                        satisfyConstraint(i, i + 1, restDx * widthGrowth)
                    }
                    if (r + 1 < rows) {
                        val dyScale = if (r == rows - 2) tatterScale[c] else 1f
                        satisfyConstraint(i, i + cols, restDy * dyScale)
                    }
                    if (c + 1 < cols && r + 1 < rows) {
                        satisfyConstraint(i, i + cols + 1, restDiag * 1.15f)
                        satisfyConstraint(i + 1, i + cols, restDiag * 1.15f)
                    }
                }
            }

            // Re-pin row 0 and collide body spheres + ground plane
            for (c in 0 until cols) {
                val u = (c.toFloat() / (cols - 1)) - 0.5f
                val span = u * 0.44f
                val wrapBack = 0.11f + (1f - kotlin.math.abs(u) * 1.6f) * 0.06f
                pos[c].set(
                    collarCenter.x + rightX * span + backX * wrapBack,
                    collarCenter.y - kotlin.math.abs(u) * 0.04f,
                    collarCenter.z + rightZ * span + backZ * wrapBack
                )
            }
            for (i in cols until count) {
                collideSphere(pos[i], torsoCollisionCenter, 0.25f)
                collideSphere(pos[i], pelvisCollisionCenter, 0.24f)
                if (pos[i].y < 0.04f) pos[i].y = 0.04f
            }
        }

        rebuildNormalsAndBuffer()
    }

    private fun satisfyConstraint(a: Int, b: Int, targetDist: Float) {
        val pa = pos[a]
        val pb = pos[b]
        val dx = pb.x - pa.x
        val dy = pb.y - pa.y
        val dz = pb.z - pa.z
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        if (dist < 1e-5f) return
        val diff = (dist - targetDist) / dist
        val aPinned = a < cols
        val bPinned = b < cols
        when {
            aPinned && bPinned -> return
            aPinned -> {
                pb.x -= dx * diff
                pb.y -= dy * diff
                pb.z -= dz * diff
            }
            bPinned -> {
                pa.x += dx * diff
                pa.y += dy * diff
                pa.z += dz * diff
            }
            else -> {
                val half = diff * 0.5f
                pa.x += dx * half
                pa.y += dy * half
                pa.z += dz * half
                pb.x -= dx * half
                pb.y -= dy * half
                pb.z -= dz * half
            }
        }
    }

    private fun collideSphere(p: Vec3, center: Vec3, radius: Float) {
        val dx = p.x - center.x
        val dy = p.y - center.y
        val dz = p.z - center.z
        val distSq = dx * dx + dy * dy + dz * dz
        if (distSq < radius * radius && distSq > 1e-6f) {
            val dist = sqrt(distSq)
            val push = radius / dist
            p.x = center.x + dx * push
            p.y = center.y + dy * push
            p.z = center.z + dz * push
        }
    }

    private fun rebuildNormalsAndBuffer() {
        for (i in 0 until count) normals[i].set(0f, 0f, 0f)
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val i0 = r * cols + c
                val i1 = i0 + 1
                val i2 = (r + 1) * cols + c
                val i3 = i2 + 1
                addFaceNormal(i0, i2, i3)
                addFaceNormal(i0, i3, i1)
            }
        }
        for (r in 0 until rows) {
            val v = r.toFloat() / (rows - 1)
            for (c in 0 until cols) {
                val i = r * cols + c
                val u = c.toFloat() / (cols - 1)
                val n = normals[i]
                if (n.lengthSq() < 1e-6f) n.set(0f, 0f, -1f) else n.normalize()
                val off = i * 9
                vertexData[off] = pos[i].x
                vertexData[off + 1] = pos[i].y
                vertexData[off + 2] = pos[i].z
                vertexData[off + 3] = n.x
                vertexData[off + 4] = n.y
                vertexData[off + 5] = n.z
                vertexData[off + 6] = u
                vertexData[off + 7] = v
                vertexData[off + 8] = MaterialId.CRIMSON_CLOTH
            }
        }
        gpuMesh?.updateVertices(vertexData, vertexBuffer)
    }

    private fun addFaceNormal(ia: Int, ib: Int, ic: Int) {
        val a = pos[ia]; val b = pos[ib]; val c = pos[ic]
        val ux = b.x - a.x; val uy = b.y - a.y; val uz = b.z - a.z
        val vx = c.x - a.x; val vy = c.y - a.y; val vz = c.z - a.z
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        normals[ia].x += nx; normals[ia].y += ny; normals[ia].z += nz
        normals[ib].x += nx; normals[ib].y += ny; normals[ib].z += nz
        normals[ic].x += nx; normals[ic].y += ny; normals[ic].z += nz
    }

    fun release() {
        gpuMesh?.release()
        gpuMesh = null
    }
}
