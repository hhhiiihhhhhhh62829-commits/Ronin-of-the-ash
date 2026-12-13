package com.example.game.assets

import com.example.game.math.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin GLB (glTF 2.0 Binary) loader & bone animation extractor.
 * Works identically on Android runtime and pure JVM unit tests with zero external dependencies.
 */
data class GlbSubMesh(
    val vertices: FloatArray, // 12 floats per vertex: px,py,pz, nx,ny,nz, u,v, r,g,b, roughness/metallic packed
    val indices: IntArray,
    val baseColorR: Float,
    val baseColorG: Float,
    val baseColorB: Float,
    val metallic: Float,
    val roughness: Float,
    val textureIndex: Int
)

data class GlbAnimationTrack(
    val normalizedBone: String,
    val times: FloatArray,
    val rotations: FloatArray?, // 4 floats (x,y,z,w) per keyframe
    val translations: FloatArray? // 3 floats (x,y,z) per keyframe
)

data class GlbAnimationClip(
    val name: String,
    val duration: Float,
    val tracks: Map<String, GlbAnimationTrack>
)

data class ParsedGlbModel(
    val fileName: String,
    val subMeshes: List<GlbSubMesh>,
    val embeddedTextures: List<ByteArray>,
    val animations: List<GlbAnimationClip>,
    val boundsMin: Vec3,
    val boundsMax: Vec3,
    val boneNames: Set<String>
)

data class SampledBoneRotation(
    val pitch: Float,
    val yaw: Float,
    val roll: Float
)

object GlbLoader {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    fun parse(fileName: String, bytes: ByteArray): ParsedGlbModel? {
        if (bytes.size < 20) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.getInt(0)
        val version = buf.getInt(4)
        if (magic != GLB_MAGIC || version != 2) return null

        var offset = 12
        var jsonBytes: ByteArray? = null
        var binOffset = -1
        var binLength = 0

        while (offset + 8 <= bytes.size) {
            val chunkLen = buf.getInt(offset)
            val chunkType = buf.getInt(offset + 4)
            val dataStart = offset + 8
            if (chunkLen < 0 || dataStart + chunkLen > bytes.size) break
            if (chunkType == CHUNK_JSON && jsonBytes == null) {
                jsonBytes = bytes.copyOfRange(dataStart, dataStart + chunkLen)
            } else if (chunkType == CHUNK_BIN && binOffset < 0) {
                binOffset = dataStart
                binLength = chunkLen
            }
            offset = dataStart + chunkLen
        }

        val jsonText = jsonBytes?.toString(Charsets.UTF_8) ?: return null
        val root = MiniJson.parseObject(jsonText) ?: return null

        val binBuf = if (binOffset >= 0) {
            ByteBuffer.wrap(bytes, binOffset, binLength).order(ByteOrder.LITTLE_ENDIAN)
        } else {
            ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)
        }
        val binStart = if (binOffset >= 0) binOffset else 0

        val bufferViews = root.arr("bufferViews")
        val accessors = root.arr("accessors")
        val materials = root.arr("materials")
        val textures = root.arr("textures")
        val images = root.arr("images")
        val meshes = root.arr("meshes")
        val nodes = root.arr("nodes")
        val scenes = root.arr("scenes")
        val animationsArr = root.arr("animations")

        // Extract embedded PNG/JPEG textures
        val embeddedTextures = ArrayList<ByteArray>(images.size)
        for (imgAny in images) {
            val imgObj = imgAny as? MiniJson.Obj
            val bvIdx = imgObj?.intOrNull("bufferView")
            if (bvIdx != null && bvIdx in bufferViews.indices) {
                val bv = bufferViews[bvIdx] as? MiniJson.Obj
                if (bv != null) {
                    val bOff = binStart + bv.int("byteOffset", 0)
                    val bLen = bv.int("byteLength", 0)
                    if (bOff >= 0 && bLen > 0 && bOff + bLen <= bytes.size) {
                        embeddedTextures.add(bytes.copyOfRange(bOff, bOff + bLen))
                        continue
                    }
                }
            }
            embeddedTextures.add(ByteArray(0))
        }

        // Compute world transform for each node in active scene (or all root nodes)
        val nodeWorldMats = Array(nodes.size) { identityMat4() }
        val hasParent = BooleanArray(nodes.size)
        val boneNames = LinkedHashSet<String>()

        for (i in nodes.indices) {
            val nObj = nodes[i] as? MiniJson.Obj ?: continue
            nObj.strOrNull("name")?.let { boneNames.add(normalizeBoneName(it)) }
            for (c in nObj.arr("children")) {
                val ci = (c as? Number)?.toInt() ?: continue
                if (ci in hasParent.indices) hasParent[ci] = true
            }
        }

        fun traverseNode(idx: Int, parentMat: FloatArray) {
            val nObj = nodes.getOrNull(idx) as? MiniJson.Obj ?: return
            val local = nodeLocalMatrix(nObj)
            val world = mulMat4(parentMat, local)
            nodeWorldMats[idx] = world
            for (c in nObj.arr("children")) {
                val ci = (c as? Number)?.toInt() ?: continue
                if (ci in nodes.indices) traverseNode(ci, world)
            }
        }

        val defaultSceneIdx = root.int("scene", 0)
        val sceneNodes = (scenes.getOrNull(defaultSceneIdx) as? MiniJson.Obj)?.arr("nodes")
        if (sceneNodes != null && sceneNodes.isNotEmpty()) {
            for (rn in sceneNodes) {
                val ni = (rn as? Number)?.toInt() ?: continue
                if (ni in nodes.indices) traverseNode(ni, identityMat4())
            }
        } else {
            for (i in nodes.indices) {
                if (!hasParent[i]) traverseNode(i, identityMat4())
            }
        }

        // Build meshes transformed into scene root coordinates
        val subMeshes = ArrayList<GlbSubMesh>()
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY

        val reader = BinReader(bytes, binStart, binLength, bufferViews, accessors)

        fun appendMesh(meshIdx: Int, worldMat: FloatArray) {
            val meshObj = meshes.getOrNull(meshIdx) as? MiniJson.Obj ?: return
            val prims = meshObj.arr("primitives")
            val normalMat = upperLeft3x3(worldMat)

            for (pAny in prims) {
                val prim = pAny as? MiniJson.Obj ?: continue
                val mode = prim.int("mode", 4)
                if (mode != 4) continue // TRIANGLES only
                val attrs = prim.obj("attributes") ?: continue
                val posAcc = attrs.intOrNull("POSITION") ?: continue
                val normAcc = attrs.intOrNull("NORMAL")
                val uvAcc = attrs.intOrNull("TEXCOORD_0")
                val idxAcc = prim.intOrNull("indices")

                val positions = reader.readVec3Array(posAcc) ?: continue
                val vCount = positions.size / 3
                if (vCount == 0) continue

                val normals = if (normAcc != null) reader.readVec3Array(normAcc) else null
                val uvs = if (uvAcc != null) reader.readVec2Array(uvAcc) else null

                val indices: IntArray = if (idxAcc != null) {
                    reader.readIndices(idxAcc) ?: IntArray(vCount) { it }
                } else {
                    IntArray(vCount) { it }
                }

                // Material PBR info
                var baseR = 0.72f; var baseG = 0.72f; var baseB = 0.75f
                var metallic = 0.25f; var roughness = 0.55f
                var texIdx = -1
                val matIdx = prim.intOrNull("material")
                if (matIdx != null && matIdx in materials.indices) {
                    val matObj = materials[matIdx] as? MiniJson.Obj
                    val pbr = matObj?.obj("pbrMetallicRoughness")
                    if (pbr != null) {
                        val bcf = pbr.arr("baseColorFactor")
                        if (bcf.size >= 3) {
                            baseR = (bcf[0] as? Number)?.toFloat() ?: baseR
                            baseG = (bcf[1] as? Number)?.toFloat() ?: baseG
                            baseB = (bcf[2] as? Number)?.toFloat() ?: baseB
                        }
                        metallic = pbr.float("metallicFactor", 0.35f).coerceIn(0f, 1f)
                        roughness = pbr.float("roughnessFactor", 0.50f).coerceIn(0.05f, 1f)
                        val baseTexObj = pbr.obj("baseColorTexture")
                        val tIdx = baseTexObj?.intOrNull("index")
                        if (tIdx != null && tIdx in textures.indices) {
                            val texObj = textures[tIdx] as? MiniJson.Obj
                            val imgIdx = texObj?.intOrNull("source")
                            if (imgIdx != null && imgIdx in embeddedTextures.indices && embeddedTextures[imgIdx].isNotEmpty()) {
                                texIdx = imgIdx
                            }
                        }
                    }
                }

                // 12 floats per vertex: px,py,pz, nx,ny,nz, u,v, r,g,b, roughMetPacked
                val outVerts = FloatArray(vCount * 12)
                val packedRm = (metallic.coerceIn(0f, 0.99f) * 100f).toInt() + roughness.coerceIn(0.05f, 0.99f)
                for (i in 0 until vCount) {
                    val px = positions[i * 3]
                    val py = positions[i * 3 + 1]
                    val pz = positions[i * 3 + 2]
                    val wx = worldMat[0] * px + worldMat[4] * py + worldMat[8] * pz + worldMat[12]
                    val wy = worldMat[1] * px + worldMat[5] * py + worldMat[9] * pz + worldMat[13]
                    val wz = worldMat[2] * px + worldMat[6] * py + worldMat[10] * pz + worldMat[14]

                    if (wx < minX) minX = wx; if (wy < minY) minY = wy; if (wz < minZ) minZ = wz
                    if (wx > maxX) maxX = wx; if (wy > maxY) maxY = wy; if (wz > maxZ) maxZ = wz

                    var nx = normals?.get(i * 3) ?: 0f
                    var ny = normals?.get(i * 3 + 1) ?: 1f
                    var nz = normals?.get(i * 3 + 2) ?: 0f
                    val wnx = normalMat[0] * nx + normalMat[3] * ny + normalMat[6] * nz
                    val wny = normalMat[1] * nx + normalMat[4] * ny + normalMat[7] * nz
                    val wnz = normalMat[2] * nx + normalMat[5] * ny + normalMat[8] * nz
                    val nLen = sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)

                    val o = i * 12
                    outVerts[o] = wx; outVerts[o + 1] = wy; outVerts[o + 2] = wz
                    outVerts[o + 3] = wnx / nLen; outVerts[o + 4] = wny / nLen; outVerts[o + 5] = wnz / nLen
                    outVerts[o + 6] = uvs?.get(i * 2) ?: 0f
                    outVerts[o + 7] = uvs?.get(i * 2 + 1) ?: 0f
                    outVerts[o + 8] = baseR
                    outVerts[o + 9] = baseG
                    outVerts[o + 10] = baseB
                    outVerts[o + 11] = packedRm
                }

                subMeshes.add(
                    GlbSubMesh(
                        vertices = outVerts,
                        indices = indices,
                        baseColorR = baseR,
                        baseColorG = baseG,
                        baseColorB = baseB,
                        metallic = metallic,
                        roughness = roughness,
                        textureIndex = texIdx
                    )
                )
            }
        }

        var attachedAnyNodeMesh = false
        for (i in nodes.indices) {
            val nObj = nodes[i] as? MiniJson.Obj ?: continue
            val mIdx = nObj.intOrNull("mesh") ?: continue
            attachedAnyNodeMesh = true
            appendMesh(mIdx, nodeWorldMats[i])
        }
        if (!attachedAnyNodeMesh) {
            for (mIdx in meshes.indices) {
                appendMesh(mIdx, identityMat4())
            }
        }

        // Parse animations & bone tracks
        val parsedAnims = ArrayList<GlbAnimationClip>(animationsArr.size)
        for (animAny in animationsArr) {
            val animObj = animAny as? MiniJson.Obj ?: continue
            val clipName = animObj.strOrNull("name") ?: fileName.substringBeforeLast('.')
            val samplers = animObj.arr("samplers")
            val channels = animObj.arr("channels")

            val tracks = LinkedHashMap<String, GlbAnimationTrack>()
            val rotMap = HashMap<String, Pair<FloatArray, FloatArray>>()
            val transMap = HashMap<String, Pair<FloatArray, FloatArray>>()
            var maxDuration = 0.1f

            for (chAny in channels) {
                val ch = chAny as? MiniJson.Obj ?: continue
                val samplerIdx = ch.intOrNull("sampler") ?: continue
                val target = ch.obj("target") ?: continue
                val nodeIdx = target.intOrNull("node") ?: continue
                val path = target.strOrNull("path") ?: continue
                if (samplerIdx !in samplers.indices || nodeIdx !in nodes.indices) continue

                val nodeName = (nodes[nodeIdx] as? MiniJson.Obj)?.strOrNull("name") ?: "node_$nodeIdx"
                val normBone = normalizeBoneName(nodeName)
                boneNames.add(normBone)

                val sampler = samplers[samplerIdx] as? MiniJson.Obj ?: continue
                val inAcc = sampler.intOrNull("input") ?: continue
                val outAcc = sampler.intOrNull("output") ?: continue
                val times = reader.readScalarFloatArray(inAcc) ?: continue
                if (times.isEmpty()) continue
                maxDuration = max(maxDuration, times.last())

                when (path) {
                    "rotation" -> {
                        val rots = reader.readVec4Array(outAcc) ?: continue
                        rotMap[normBone] = times to rots
                    }
                    "translation" -> {
                        val trans = reader.readVec3Array(outAcc) ?: continue
                        transMap[normBone] = times to trans
                    }
                }
            }

            val allBones = rotMap.keys + transMap.keys
            for (b in allBones) {
                val rPair = rotMap[b]
                val tPair = transMap[b]
                val times = rPair?.first ?: tPair?.first ?: continue
                tracks[b] = GlbAnimationTrack(
                    normalizedBone = b,
                    times = times,
                    rotations = rPair?.second,
                    translations = tPair?.second
                )
            }
            if (tracks.isNotEmpty()) {
                parsedAnims.add(GlbAnimationClip(clipName, maxDuration, tracks))
            }
        }

        if (minX.isInfinite()) {
            minX = 0f; minY = 0f; minZ = 0f; maxX = 1f; maxY = 1f; maxZ = 1f
        }

        return ParsedGlbModel(
            fileName = fileName,
            subMeshes = subMeshes,
            embeddedTextures = embeddedTextures,
            animations = parsedAnims,
            boundsMin = Vec3(minX, minY, minZ),
            boundsMax = Vec3(maxX, maxY, maxZ),
            boneNames = boneNames
        )
    }

    /**
     * Normalizes common Mixamo / Blender / glTF skeleton bone names to canonical lowercase keys
     * so `.glb` animation clips bind seamlessly onto our named rig joints.
     */
    fun normalizeBoneName(raw: String): String {
        val cleaned = raw.lowercase()
            .removePrefix("mixamorig:")
            .removePrefix("mixamorig_")
            .replace("armature|", "")
            .replace("skeleton|", "")
            .replace("_", "")
            .replace("-", "")
            .replace(".", "")
            .trim()
        return when {
            cleaned == "hips" || cleaned == "pelvis" || cleaned == "root" -> "pelvis"
            cleaned == "spine" -> "spine"
            cleaned == "spine1" || cleaned == "spine2" || cleaned == "chest" || cleaned == "upperchest" -> "chest"
            cleaned == "head" || cleaned == "neck" -> "head"
            cleaned.contains("leftarm") || cleaned.contains("leftupperarm") || cleaned == "lupperarm" -> "leftshoulder"
            cleaned.contains("leftforearm") || cleaned.contains("leftlowerarm") || cleaned == "lforearm" -> "leftelbow"
            cleaned.contains("lefthand") || cleaned == "lhand" -> "lefthand"
            cleaned.contains("rightarm") || cleaned.contains("rightupperarm") || cleaned == "rupperarm" -> "rightshoulder"
            cleaned.contains("rightforearm") || cleaned.contains("rightlowerarm") || cleaned == "rforearm" -> "rightelbow"
            cleaned.contains("righthand") || cleaned == "rhand" -> "righthand"
            cleaned.contains("leftupleg") || cleaned.contains("leftthigh") || cleaned == "lthigh" -> "lefthip"
            cleaned.contains("leftleg") || cleaned.contains("leftshin") || cleaned == "lcalf" -> "leftknee"
            cleaned.contains("leftfoot") || cleaned == "lfoot" -> "leftfoot"
            cleaned.contains("rightupleg") || cleaned.contains("rightthigh") || cleaned == "rthigh" -> "righthip"
            cleaned.contains("rightleg") || cleaned.contains("rightshin") || cleaned == "rcalf" -> "rightknee"
            cleaned.contains("rightfoot") || cleaned == "rfoot" -> "rightfoot"
            cleaned.contains("weapon") || cleaned.contains("sword") || cleaned.contains("katana") -> "weapongrip"
            else -> cleaned
        }
    }

    /**
     * Evaluates Euler pitch/yaw/roll (radians) from a bone's quaternion track at normalized progress [0..1].
     */
    fun sampleTrackEuler(clip: GlbAnimationClip, canonicalBone: String, progress: Float): SampledBoneRotation? {
        val track = clip.tracks[canonicalBone] ?: return null
        val rots = track.rotations ?: return null
        val times = track.times
        if (times.isEmpty() || rots.size < 4) return null

        val tTarget = progress.coerceIn(0f, 1f) * clip.duration
        var k0 = 0
        var k1 = 0
        for (i in 0 until times.size - 1) {
            if (tTarget >= times[i] && tTarget <= times[i + 1]) {
                k0 = i; k1 = i + 1; break
            }
            if (tTarget > times[i]) {
                k0 = i; k1 = i
            }
        }
        val span = (times[k1] - times[k0]).coerceAtLeast(1e-5f)
        val alpha = if (k0 == k1) 0f else ((tTarget - times[k0]) / span).coerceIn(0f, 1f)

        val o0 = k0 * 4
        val o1 = k1 * 4
        if (o1 + 3 >= rots.size) return null

        val qx = rots[o0] + (rots[o1] - rots[o0]) * alpha
        val qy = rots[o0 + 1] + (rots[o1 + 1] - rots[o0 + 1]) * alpha
        val qz = rots[o0 + 2] + (rots[o1 + 2] - rots[o0 + 2]) * alpha
        val qw = rots[o0 + 3] + (rots[o1 + 3] - rots[o0 + 3]) * alpha
        val inv = 1f / sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-5f)
        val x = qx * inv; val y = qy * inv; val z = qz * inv; val w = qw * inv

        val sinrCosp = 2f * (w * x + y * z)
        val cosrCosp = 1f - 2f * (x * x + y * y)
        val pitch = atan2(sinrCosp, cosrCosp)

        val sinp = (2f * (w * y - z * x)).coerceIn(-1f, 1f)
        val yaw = asin(sinp)

        val sinyCosp = 2f * (w * z + x * y)
        val cosyCosp = 1f - 2f * (y * y + z * z)
        val roll = atan2(sinyCosp, cosyCosp)

        return SampledBoneRotation(pitch = pitch, yaw = yaw, roll = roll)
    }

    private fun nodeLocalMatrix(n: MiniJson.Obj): FloatArray {
        val mArr = n.arr("matrix")
        if (mArr.size == 16) {
            return FloatArray(16) { (mArr[it] as? Number)?.toFloat() ?: 0f }
        }
        val tArr = n.arr("translation")
        val tx = (tArr.getOrNull(0) as? Number)?.toFloat() ?: 0f
        val ty = (tArr.getOrNull(1) as? Number)?.toFloat() ?: 0f
        val tz = (tArr.getOrNull(2) as? Number)?.toFloat() ?: 0f

        val rArr = n.arr("rotation")
        val rx = (rArr.getOrNull(0) as? Number)?.toFloat() ?: 0f
        val ry = (rArr.getOrNull(1) as? Number)?.toFloat() ?: 0f
        val rz = (rArr.getOrNull(2) as? Number)?.toFloat() ?: 0f
        val rw = (rArr.getOrNull(3) as? Number)?.toFloat() ?: 1f

        val sArr = n.arr("scale")
        val sx = (sArr.getOrNull(0) as? Number)?.toFloat() ?: 1f
        val sy = (sArr.getOrNull(1) as? Number)?.toFloat() ?: 1f
        val sz = (sArr.getOrNull(2) as? Number)?.toFloat() ?: 1f

        val x2 = rx + rx; val y2 = ry + ry; val z2 = rz + rz
        val xx = rx * x2; val xy = rx * y2; val xz = rx * z2
        val yy = ry * y2; val yz = ry * z2; val zz = rz * z2
        val wx = rw * x2; val wy = rw * y2; val wz = rw * z2

        return floatArrayOf(
            (1f - (yy + zz)) * sx, (xy + wz) * sx, (xz - wy) * sx, 0f,
            (xy - wz) * sy, (1f - (xx + zz)) * sy, (yz + wx) * sy, 0f,
            (xz + wy) * sz, (yz - wx) * sz, (1f - (xx + yy)) * sz, 0f,
            tx, ty, tz, 1f
        )
    }

    private fun identityMat4() = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    private fun mulMat4(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0..3) {
            for (row in 0..3) {
                out[col * 4 + row] =
                    a[row] * b[col * 4] +
                        a[4 + row] * b[col * 4 + 1] +
                        a[8 + row] * b[col * 4 + 2] +
                        a[12 + row] * b[col * 4 + 3]
            }
        }
        return out
    }

    private fun upperLeft3x3(m: FloatArray) = floatArrayOf(
        m[0], m[1], m[2],
        m[4], m[5], m[6],
        m[8], m[9], m[10]
    )

    private class BinReader(
        private val bytes: ByteArray,
        private val binStart: Int,
        private val binLength: Int,
        private val bufferViews: List<Any?>,
        private val accessors: List<Any?>
    ) {
        private val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        private fun resolve(accIdx: Int): Triple<Int, Int, MiniJson.Obj>? {
            val acc = accessors.getOrNull(accIdx) as? MiniJson.Obj ?: return null
            val bvIdx = acc.intOrNull("bufferView") ?: return null
            val bv = bufferViews.getOrNull(bvIdx) as? MiniJson.Obj ?: return null
            val baseOffset = binStart + bv.int("byteOffset", 0) + acc.int("byteOffset", 0)
            val count = acc.int("count", 0)
            val stride = bv.int("byteStride", 0)
            return Triple(baseOffset, stride, acc)
        }

        fun readScalarFloatArray(accIdx: Int): FloatArray? {
            val (base, stride, acc) = resolve(accIdx) ?: return null
            val count = acc.int("count", 0)
            val step = if (stride > 0) stride else 4
            if (base < 0 || base + count * step > binStart + binLength) return null
            return FloatArray(count) { i -> bb.getFloat(base + i * step) }
        }

        fun readVec2Array(accIdx: Int): FloatArray? {
            val (base, stride, acc) = resolve(accIdx) ?: return null
            val count = acc.int("count", 0)
            val step = if (stride > 0) stride else 8
            if (base < 0 || base + count * step > binStart + binLength) return null
            val out = FloatArray(count * 2)
            for (i in 0 until count) {
                val p = base + i * step
                out[i * 2] = bb.getFloat(p)
                out[i * 2 + 1] = bb.getFloat(p + 4)
            }
            return out
        }

        fun readVec3Array(accIdx: Int): FloatArray? {
            val (base, stride, acc) = resolve(accIdx) ?: return null
            val count = acc.int("count", 0)
            val step = if (stride > 0) stride else 12
            if (base < 0 || base + (count - 1) * step + 12 > binStart + binLength) return null
            val out = FloatArray(count * 3)
            for (i in 0 until count) {
                val p = base + i * step
                out[i * 3] = bb.getFloat(p)
                out[i * 3 + 1] = bb.getFloat(p + 4)
                out[i * 3 + 2] = bb.getFloat(p + 8)
            }
            return out
        }

        fun readVec4Array(accIdx: Int): FloatArray? {
            val (base, stride, acc) = resolve(accIdx) ?: return null
            val count = acc.int("count", 0)
            val step = if (stride > 0) stride else 16
            if (base < 0 || base + (count - 1) * step + 16 > binStart + binLength) return null
            val out = FloatArray(count * 4)
            for (i in 0 until count) {
                val p = base + i * step
                out[i * 4] = bb.getFloat(p)
                out[i * 4 + 1] = bb.getFloat(p + 4)
                out[i * 4 + 2] = bb.getFloat(p + 8)
                out[i * 4 + 3] = bb.getFloat(p + 12)
            }
            return out
        }

        fun readIndices(accIdx: Int): IntArray? {
            val (base, stride, acc) = resolve(accIdx) ?: return null
            val count = acc.int("count", 0)
            val compType = acc.int("componentType", 5123)
            return when (compType) {
                5121 -> { // UNSIGNED_BYTE
                    val step = if (stride > 0) stride else 1
                    if (base + count * step > binStart + binLength) return null
                    IntArray(count) { i -> bytes[base + i * step].toInt() and 0xFF }
                }
                5123 -> { // UNSIGNED_SHORT
                    val step = if (stride > 0) stride else 2
                    if (base + (count - 1) * step + 2 > binStart + binLength) return null
                    IntArray(count) { i -> bb.getShort(base + i * step).toInt() and 0xFFFF }
                }
                5125 -> { // UNSIGNED_INT
                    val step = if (stride > 0) stride else 4
                    if (base + (count - 1) * step + 4 > binStart + binLength) return null
                    IntArray(count) { i -> bb.getInt(base + i * step) }
                }
                else -> null
            }
        }
    }
}

/**
 * Tiny pure-Kotlin JSON parser so GLB JSON chunks and GitHub API manifests parse cleanly
 * both on Android devices and in non-Robolectric JVM tests.
 */
object MiniJson {
    class Obj(val map: Map<String, Any?>) {
        fun strOrNull(key: String): String? = map[key] as? String
        fun int(key: String, def: Int = 0): Int = (map[key] as? Number)?.toInt() ?: def
        fun intOrNull(key: String): Int? = (map[key] as? Number)?.toInt()
        fun float(key: String, def: Float = 0f): Float = (map[key] as? Number)?.toFloat() ?: def
        fun obj(key: String): Obj? = map[key] as? Obj
        @Suppress("UNCHECKED_CAST")
        fun arr(key: String): List<Any?> = (map[key] as? List<Any?>) ?: emptyList()
    }

    fun parseObject(text: String): Obj? = Parser(text).parseValue() as? Obj
    @Suppress("UNCHECKED_CAST")
    fun parseArray(text: String): List<Any?>? = Parser(text).parseValue() as? List<Any?>

    private class Parser(private val s: String) {
        private var pos = 0

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun parseValue(): Any? {
            skipWs()
            if (pos >= s.length) return null
            return when (val ch = s[pos]) {
                '{' -> parseObj()
                '[' -> parseArr()
                '"' -> parseStr()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                '-', in '0'..'9' -> parseNum()
                else -> null
            }
        }

        private fun parseObj(): Obj {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < s.length && s[pos] == '}') { pos++; return Obj(map) }
            while (pos < s.length) {
                skipWs()
                val key = parseStr()
                skipWs()
                if (pos < s.length && s[pos] == ':') pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos < s.length && s[pos] == ',') { pos++; continue }
                if (pos < s.length && s[pos] == '}') { pos++; break }
                break
            }
            return Obj(map)
        }

        private fun parseArr(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < s.length && s[pos] == ']') { pos++; return list }
            while (pos < s.length) {
                list.add(parseValue())
                skipWs()
                if (pos < s.length && s[pos] == ',') { pos++; continue }
                if (pos < s.length && s[pos] == ']') { pos++; break }
                break
            }
            return list
        }

        private fun parseStr(): String {
            if (pos >= s.length || s[pos] != '"') return ""
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                if (c == '"') break
                if (c == '\\' && pos < s.length) {
                    val esc = s[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (pos + 4 <= s.length) {
                            sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseNum(): Number {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] in "+-.eE")) pos++
            val tok = s.substring(start, pos)
            return if (tok.contains('.') || tok.contains('e') || tok.contains('E')) {
                tok.toDoubleOrNull() ?: 0.0
            } else {
                tok.toLongOrNull() ?: 0L
            }
        }
    }
}
