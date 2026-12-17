package com.example.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.example.domain.model.Camera3DConfig
import com.example.domain.model.Keyframe3D
import com.example.domain.model.Lighting3DConfig
import com.example.domain.model.Mesh3DPreset
import com.example.domain.model.Scene3DObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float)
data class TriFace(val a: Int, val b: Int, val c: Int, val baseColor: Int? = null)
data class Mesh3D(val vertices: List<Vec3>, val faces: List<TriFace>)

object Engine3DRenderer {
    private val glbCache = LinkedHashMap<String, Mesh3D>()

    fun loadGlbCached(path: String): Mesh3D? {
        glbCache[path]?.let { return it }
        val file = File(path)
        if (!file.exists()) return null
        val parsed = runCatching {
            val bytes = file.readBytes()
            if (path.endsWith(".gltf", ignoreCase = true)) {
                parseGltfJson(String(bytes))
            } else {
                parseGlbBytes(bytes)
            }
        }.getOrNull() ?: return null
        if (glbCache.size > 6) glbCache.clear()
        glbCache[path] = parsed
        return parsed
    }

    /**
     * Parses standard binary glTF 2.0 (.glb) container (magic 0x46546C67)
     * extracting first primitive's POSITION (VEC3) and triangle INDICES.
     */
    fun parseGlbBytes(bytes: ByteArray): Mesh3D? {
        if (bytes.size < 20) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        if (magic != 0x46546C67) return null // "glTF"
        buf.int // version
        buf.int // length

        var jsonStr: String? = null
        var binChunk: ByteArray? = null

        while (buf.remaining() >= 8) {
            val chunkLen = buf.int
            val chunkType = buf.int
            if (chunkLen < 0 || chunkLen > buf.remaining()) break
            val chunkBytes = ByteArray(chunkLen)
            buf.get(chunkBytes)
            when (chunkType) {
                0x4E4F534A -> jsonStr = String(chunkBytes, Charsets.UTF_8) // JSON
                0x004E4942 -> binChunk = chunkBytes // BIN
            }
        }
        if (jsonStr == null || binChunk == null) return null
        val root = Json.parseToJsonElement(jsonStr).jsonObject
        return extractMeshFromGltf(root, binChunk)
    }

    fun parseGltfJson(jsonText: String): Mesh3D? {
        val root = Json.parseToJsonElement(jsonText).jsonObject
        val buffers = root["buffers"]?.jsonArray ?: return null
        if (buffers.isEmpty()) return null
        val uri = buffers[0].jsonObject["uri"]?.jsonPrimitive?.content ?: return null
        if (!uri.startsWith("data:") || !uri.contains("base64,")) return null
        val b64 = uri.substringAfter("base64,")
        val bin = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        return extractMeshFromGltf(root, bin)
    }

    private fun extractMeshFromGltf(root: JsonObject, bin: ByteArray): Mesh3D? {
        val meshes = root["meshes"]?.jsonArray ?: return null
        if (meshes.isEmpty()) return null
        val prim = meshes[0].jsonObject["primitives"]?.jsonArray?.getOrNull(0)?.jsonObject ?: return null
        val attrs = prim["attributes"]?.jsonObject ?: return null
        val posIdx = attrs["POSITION"]?.jsonPrimitive?.intOrNull ?: -1
        if (posIdx < 0) return null

        val accessors = root["accessors"]?.jsonArray ?: return null
        val bufferViews = root["bufferViews"]?.jsonArray ?: return null

        val posAcc = accessors[posIdx].jsonObject
        val posViewIdx = posAcc["bufferView"]?.jsonPrimitive?.intOrNull ?: return null
        val posView = bufferViews[posViewIdx].jsonObject
        val posOffset = (posView["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0) +
            (posAcc["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0)
        val posStride = (posView["byteStride"]?.jsonPrimitive?.intOrNull ?: 12).coerceAtLeast(12)
        val posCount = posAcc["count"]?.jsonPrimitive?.intOrNull ?: return null

        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        val rawVerts = ArrayList<Vec3>(posCount)
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE

        for (i in 0 until posCount) {
            val base = posOffset + i * posStride
            if (base + 12 > bin.size) break
            val x = bb.getFloat(base)
            val y = bb.getFloat(base + 4)
            val z = bb.getFloat(base + 8)
            rawVerts.add(Vec3(x, y, z))
            minX = min(minX, x); maxX = max(maxX, x)
            minY = min(minY, y); maxY = max(maxY, y)
            minZ = min(minZ, z); maxZ = max(maxZ, z)
        }
        if (rawVerts.isEmpty()) return null

        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val cz = (minZ + maxZ) / 2f
        val span = maxOf(maxX - minX, maxY - minY, maxZ - minZ, 0.001f)
        val normScale = 1.8f / span
        val verts = rawVerts.map { Vec3((it.x - cx) * normScale, (it.y - cy) * normScale, (it.z - cz) * normScale) }

        val faces = mutableListOf<TriFace>()
        val indIdx = prim["indices"]?.jsonPrimitive?.intOrNull ?: -1
        if (indIdx >= 0) {
            val indAcc = accessors[indIdx].jsonObject
            val indViewIdx = indAcc["bufferView"]?.jsonPrimitive?.intOrNull ?: return null
            val indView = bufferViews[indViewIdx].jsonObject
            val indOffset = (indView["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0) +
                (indAcc["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0)
            val count = indAcc["count"]?.jsonPrimitive?.intOrNull ?: return null
            val compType = indAcc["componentType"]?.jsonPrimitive?.intOrNull ?: 5123
            val indices = IntArray(count)
            for (i in 0 until count) {
                indices[i] = when (compType) {
                    5125 -> bb.getInt(indOffset + i * 4)
                    5121 -> bin[indOffset + i].toInt() and 0xFF
                    else -> bb.getShort(indOffset + i * 2).toInt() and 0xFFFF
                }
            }
            var i = 0
            while (i + 2 < indices.size && faces.size < 4500) {
                val a = indices[i]; val b = indices[i + 1]; val c = indices[i + 2]
                if (a in verts.indices && b in verts.indices && c in verts.indices) {
                    faces.add(TriFace(a, b, c))
                }
                i += 3
            }
        } else {
            var i = 0
            while (i + 2 < verts.size && faces.size < 4500) {
                faces.add(TriFace(i, i + 1, i + 2))
                i += 3
            }
        }
        return if (faces.isNotEmpty()) Mesh3D(verts, faces) else null
    }

    fun buildPresetMesh(preset: Mesh3DPreset): Mesh3D {
        return when (preset) {
            Mesh3DPreset.STAGE_CUBE -> boxMesh(0f, 0f, 0f, 1.2f, 1.2f, 1.2f)
            Mesh3DPreset.HERO_BOT -> combineMeshes(
                // Torso
                boxMesh(0f, -0.05f, 0f, 0.85f, 0.95f, 0.55f),
                // Head
                boxMesh(0f, 0.72f, 0f, 0.58f, 0.5f, 0.5f, Color.rgb(245, 158, 11)),
                // Left/Right Arms
                boxMesh(-0.65f, 0.0f, 0f, 0.28f, 0.78f, 0.28f),
                boxMesh(0.65f, 0.0f, 0f, 0.28f, 0.78f, 0.28f),
                // Left/Right Legs
                boxMesh(-0.24f, -0.82f, 0f, 0.28f, 0.65f, 0.34f, Color.rgb(51, 65, 85)),
                boxMesh(0.24f, -0.82f, 0f, 0.28f, 0.65f, 0.34f, Color.rgb(51, 65, 85))
            )
            Mesh3DPreset.VILLAGE_HUT -> combineMeshes(
                // Clay Walls
                boxMesh(0f, -0.25f, 0f, 1.4f, 0.9f, 1.2f, Color.rgb(217, 155, 102)),
                // Thatched Pyramid Roof
                pyramidMesh(0f, 0.62f, 0f, 1.85f, 0.85f, 1.6f, Color.rgb(180, 120, 48))
            )
            Mesh3DPreset.LANTERN_TOWER -> combineMeshes(
                boxMesh(0f, -0.55f, 0f, 0.7f, 0.7f, 0.7f, Color.rgb(71, 85, 105)),
                boxMesh(0f, 0.15f, 0f, 0.5f, 0.7f, 0.5f, Color.rgb(251, 191, 36)),
                pyramidMesh(0f, 0.78f, 0f, 0.85f, 0.55f, 0.85f, Color.rgb(34, 211, 238))
            )
            Mesh3DPreset.EXPLORER_CRAFT -> combineMeshes(
                boxMesh(0f, 0f, 0f, 0.65f, 0.45f, 1.6f),
                boxMesh(0f, 0.05f, -0.1f, 2.0f, 0.12f, 0.55f, Color.rgb(245, 158, 11)),
                pyramidMesh(0f, 0.32f, 0.35f, 0.48f, 0.35f, 0.6f, Color.rgb(226, 232, 240))
            )
            Mesh3DPreset.SCENIC_TREE -> combineMeshes(
                boxMesh(0f, -0.5f, 0f, 0.32f, 0.95f, 0.32f, Color.rgb(120, 72, 42)),
                pyramidMesh(0f, 0.35f, 0f, 1.35f, 0.9f, 1.35f, Color.rgb(34, 197, 94)),
                pyramidMesh(0f, 0.85f, 0f, 0.95f, 0.75f, 0.95f, Color.rgb(74, 222, 128))
            )
        }
    }

    private fun boxMesh(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        tint: Int? = null
    ): Mesh3D {
        val hx = sx / 2f; val hy = sy / 2f; val hz = sz / 2f
        val v = listOf(
            Vec3(cx - hx, cy - hy, cz - hz), Vec3(cx + hx, cy - hy, cz - hz),
            Vec3(cx + hx, cy + hy, cz - hz), Vec3(cx - hx, cy + hy, cz - hz),
            Vec3(cx - hx, cy - hy, cz + hz), Vec3(cx + hx, cy - hy, cz + hz),
            Vec3(cx + hx, cy + hy, cz + hz), Vec3(cx - hx, cy + hy, cz + hz)
        )
        val f = listOf(
            TriFace(0, 2, 1, tint), TriFace(0, 3, 2, tint),
            TriFace(4, 5, 6, tint), TriFace(4, 6, 7, tint),
            TriFace(0, 1, 5, tint), TriFace(0, 5, 4, tint),
            TriFace(2, 3, 7, tint), TriFace(2, 7, 6, tint),
            TriFace(1, 2, 6, tint), TriFace(1, 6, 5, tint),
            TriFace(3, 0, 4, tint), TriFace(3, 4, 7, tint)
        )
        return Mesh3D(v, f)
    }

    private fun pyramidMesh(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        tint: Int? = null
    ): Mesh3D {
        val hx = sx / 2f; val hy = sy / 2f; val hz = sz / 2f
        val v = listOf(
            Vec3(cx - hx, cy - hy, cz - hz),
            Vec3(cx + hx, cy - hy, cz - hz),
            Vec3(cx + hx, cy - hy, cz + hz),
            Vec3(cx - hx, cy - hy, cz + hz),
            Vec3(cx, cy + hy, cz)
        )
        val f = listOf(
            TriFace(0, 1, 4, tint),
            TriFace(1, 2, 4, tint),
            TriFace(2, 3, 4, tint),
            TriFace(3, 0, 4, tint),
            TriFace(0, 2, 1, tint),
            TriFace(0, 3, 2, tint)
        )
        return Mesh3D(v, f)
    }

    private fun combineMeshes(vararg parts: Mesh3D): Mesh3D {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<TriFace>()
        for (p in parts) {
            val offset = verts.size
            verts.addAll(p.vertices)
            p.faces.forEach { f ->
                faces.add(TriFace(f.a + offset, f.b + offset, f.c + offset, f.baseColor))
            }
        }
        return Mesh3D(verts, faces)
    }

    fun renderScene(
        canvas: Canvas,
        width: Int,
        height: Int,
        objects: List<Scene3DObject>,
        lighting: Lighting3DConfig,
        camera: Camera3DConfig,
        progress: Float,
        timeSec: Float,
        loadGlb: (String) -> Mesh3D?
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        // Studio atmosphere backdrop
        val skyPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                Color.rgb(12, 19, 34),
                Color.rgb(24, 34, 56),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, skyPaint)

        val camYaw = (camera.yawDeg + camera.autoOrbitSpeed * timeSec * 36f) * (PI / 180.0).toFloat()
        val camPitch = camera.pitchDeg * (PI / 180.0).toFloat()
        val focal = min(w, h) * 1.15f
        val camDist = camera.distance.coerceIn(1.8f, 10f)

        // Draw perspective 3D floor grid
        draw3DFloorGrid(canvas, w, h, camYaw, camPitch, camDist, focal)

        // Normalized directional light vector
        val az = lighting.azimuthDeg * (PI / 180.0).toFloat()
        val el = lighting.elevationDeg * (PI / 180.0).toFloat()
        val lightDir = Vec3(
            cos(el) * cos(az),
            sin(el),
            cos(el) * sin(az)
        )

        data class RenderTri(
            val x1: Float, val y1: Float,
            val x2: Float, val y2: Float,
            val x3: Float, val y3: Float,
            val depth: Float,
            val color: Int
        )

        val trisToDraw = ArrayList<RenderTri>(512)

        for (obj in objects) {
            val pose = interpolate3D(obj, progress)
            val mesh = obj.glbUri?.let { loadGlb(it) } ?: buildPresetMesh(obj.meshPreset)
            val objBaseColor = StudioCanvasRenderer.parseColorSafe(obj.colorHex, Color.rgb(34, 211, 238))

            val rx = pose.rotX * (PI / 180.0).toFloat()
            val ry = pose.rotY * (PI / 180.0).toFloat()
            val rz = pose.rotZ * (PI / 180.0).toFloat()

            val worldVerts = mesh.vertices.map { v ->
                var p = Vec3(v.x * pose.scale, v.y * pose.scale, v.z * pose.scale)
                p = rotateX(p, rx)
                p = rotateY(p, ry)
                p = rotateZ(p, rz)
                p = Vec3(p.x + pose.posX, p.y + pose.posY, p.z + pose.posZ)
                p
            }

            val camVerts = worldVerts.map { p ->
                var c = rotateY(p, -camYaw)
                c = rotateX(c, -camPitch)
                Vec3(c.x, c.y, c.z + camDist)
            }

            for (face in mesh.faces) {
                val wA = worldVerts[face.a]; val wB = worldVerts[face.b]; val wC = worldVerts[face.c]
                val cA = camVerts[face.a]; val cB = camVerts[face.b]; val cC = camVerts[face.c]
                if (cA.z <= 0.3f || cB.z <= 0.3f || cC.z <= 0.3f) continue

                val sx1 = w / 2f + (cA.x / cA.z) * focal
                val sy1 = h / 2f - (cA.y / cA.z) * focal
                val sx2 = w / 2f + (cB.x / cB.z) * focal
                val sy2 = h / 2f - (cB.y / cB.z) * focal
                val sx3 = w / 2f + (cC.x / cC.z) * focal
                val sy3 = h / 2f - (cC.y / cC.z) * focal

                // Compute surface normal for shading
                val ux = wB.x - wA.x; val uy = wB.y - wA.y; val uz = wB.z - wA.z
                val vx = wC.x - wA.x; val vy = wC.y - wA.y; val vz = wC.z - wA.z
                val nx = uy * vz - uz * vy
                val ny = uz * vx - ux * vz
                val nz = ux * vy - uy * vx
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                val dot = abs((nx / nLen) * lightDir.x + (ny / nLen) * lightDir.y + (nz / nLen) * lightDir.z)
                val shade = (lighting.ambient + dot * lighting.intensity * 0.85f).coerceIn(0.15f, 1.2f)

                val base = face.baseColor ?: objBaseColor
                val r = (Color.red(base) * shade).toInt().coerceIn(0, 255)
                val g = (Color.green(base) * shade).toInt().coerceIn(0, 255)
                val b = (Color.blue(base) * shade).toInt().coerceIn(0, 255)
                val avgDepth = (cA.z + cB.z + cC.z) / 3f

                trisToDraw.add(RenderTri(sx1, sy1, sx2, sy2, sx3, sy3, avgDepth, Color.rgb(r, g, b)))
            }
        }

        trisToDraw.sortByDescending { it.depth }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            color = Color.argb(36, 255, 255, 255)
        }
        val path = Path()
        for (tri in trisToDraw) {
            path.reset()
            path.moveTo(tri.x1, tri.y1)
            path.lineTo(tri.x2, tri.y2)
            path.lineTo(tri.x3, tri.y3)
            path.close()
            fillPaint.color = tri.color
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, edgePaint)
        }
    }

    private fun draw3DFloorGrid(
        canvas: Canvas,
        w: Float,
        h: Float,
        camYaw: Float,
        camPitch: Float,
        camDist: Float,
        focal: Float
    ) {
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(55, 34, 211, 238)
            strokeWidth = 1.5f
        }
        val yFloor = -1.15f
        fun project(p: Vec3): Pair<Float, Float>? {
            var c = rotateY(p, -camYaw)
            c = rotateX(c, -camPitch)
            val z = c.z + camDist
            if (z <= 0.3f) return null
            return (w / 2f + (c.x / z) * focal) to (h / 2f - (c.y / z) * focal)
        }
        for (i in -4..4) {
            val f = i * 0.7f
            val a = project(Vec3(f, yFloor, -2.8f))
            val b = project(Vec3(f, yFloor, 2.8f))
            if (a != null && b != null) canvas.drawLine(a.first, a.second, b.first, b.second, gridPaint)
            val c = project(Vec3(-2.8f, yFloor, f))
            val d = project(Vec3(2.8f, yFloor, f))
            if (c != null && d != null) canvas.drawLine(c.first, c.second, d.first, d.second, gridPaint)
        }
    }

    private fun interpolate3D(obj: Scene3DObject, progress: Float): Keyframe3D {
        val kfs = obj.keyframes.sortedBy { it.timeFraction }
        if (kfs.isEmpty()) {
            return Keyframe3D(
                timeFraction = progress,
                posX = obj.posX, posY = obj.posY, posZ = obj.posZ,
                rotX = obj.rotX, rotY = obj.rotY, rotZ = obj.rotZ,
                scale = obj.scale
            )
        }
        if (progress <= kfs.first().timeFraction) return kfs.first()
        if (progress >= kfs.last().timeFraction) return kfs.last()
        for (i in 0 until kfs.size - 1) {
            val a = kfs[i]; val b = kfs[i + 1]
            if (progress in a.timeFraction..b.timeFraction) {
                val f = (progress - a.timeFraction) / (b.timeFraction - a.timeFraction).coerceAtLeast(0.0001f)
                return Keyframe3D(
                    timeFraction = progress,
                    posX = a.posX + (b.posX - a.posX) * f,
                    posY = a.posY + (b.posY - a.posY) * f,
                    posZ = a.posZ + (b.posZ - a.posZ) * f,
                    rotX = a.rotX + (b.rotX - a.rotX) * f,
                    rotY = a.rotY + (b.rotY - a.rotY) * f,
                    rotZ = a.rotZ + (b.rotZ - a.rotZ) * f,
                    scale = a.scale + (b.scale - a.scale) * f
                )
            }
        }
        return kfs.last()
    }

    private fun rotateX(p: Vec3, a: Float): Vec3 {
        val c = cos(a); val s = sin(a)
        return Vec3(p.x, p.y * c - p.z * s, p.y * s + p.z * c)
    }

    private fun rotateY(p: Vec3, a: Float): Vec3 {
        val c = cos(a); val s = sin(a)
        return Vec3(p.x * c + p.z * s, p.y, -p.x * s + p.z * c)
    }

    private fun rotateZ(p: Vec3, a: Float): Vec3 {
        val c = cos(a); val s = sin(a)
        return Vec3(p.x * c - p.y * s, p.x * s + p.y * c, p.z)
    }
}
