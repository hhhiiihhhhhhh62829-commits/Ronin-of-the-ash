package com.example.game.assets

import android.content.Context
import android.util.Log
import com.example.game.physics.CombatAnimState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class GraphicsQuality(val displayName: String, val description: String, val grassCount: Int, val shadowMapSize: Int, val petalCount: Int) {
    SMOOTH_60FPS("Smooth 60fps", "Balanced shadows & 700 grass blades", 700, 0, 140),
    HIGH("High RTX", "1024px moonlight shadow map & 1,400 grass", 1400, 1024, 210),
    ULTRA("Ultra RTX", "1536px soft PCF shadows & 2,200 grass", 2200, 1536, 260)
}

enum class CharacterAssetRole(val label: String, val autoFileName: String) {
    PLAYER("Player Ronin", "player.glb"),
    NINJA("Shadow Ninja", "ninja.glb"),
    BOSS("Corrupted Warlord Boss", "boss.glb")
}

data class GitHubGlbEntry(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val cdnUrl: String
)

data class GitHubAssetsUiState(
    val isRefreshing: Boolean = false,
    val offlineFallback: Boolean = false,
    val statusText: String = "Connecting to GitHub asset repository...",
    val discoveredGlbs: List<GitHubGlbEntry> = emptyList(),
    val loadedCount: Int = 0,
    val totalTargetCount: Int = 0,
    val katanaLoaded: Boolean = false,
    val sakuraLoaded: Boolean = false,
    val loadedAnimationsCount: Int = 0,
    val playerSlotSelection: String = "AUTO",
    val ninjaSlotSelection: String = "AUTO",
    val bossSlotSelection: String = "AUTO",
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH
)

/**
 * Discovers, downloads, caches, and parses `.glb` 3D models & animations from:
 * https://github.com/hhhiiihhhhhhh62829-commits/Ronin-game-assets (branch: main)
 */
class GitHubAssetManager(context: Context) {

    private val appContext = context.applicationContext
    private val cacheDir by lazy { File(appContext.cacheDir, "ronin_glb_cache").apply { mkdirs() } }
    private val prefs by lazy { appContext.getSharedPreferences("ronin_graphics_and_assets", Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val parsedModels = ConcurrentHashMap<String, ParsedGlbModel>()
    private val animationClips = ConcurrentHashMap<String, GlbAnimationClip>()

    private val _uiState = MutableStateFlow(GitHubAssetsUiState())
    val uiState: StateFlow<GitHubAssetsUiState> = _uiState.asStateFlow()

    @Volatile var assetVersion = 1
        private set

    companion object {
        private const val TAG = "GitHubAssetManager"
        private const val REPO_OWNER = "hhhiiihhhhhhh62829-commits"
        private const val REPO_NAME = "Ronin-game-assets"
        private const val BRANCH = "main"
        private const val API_ROOT = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/contents/"
        private const val CDN_ROOT = "https://cdn.jsdelivr.net/gh/$REPO_OWNER/$REPO_NAME@$BRANCH/"

        const val FILE_KATANA = "Katana by Pichuliru - 15A7InejC7.glb"
        const val FILE_SAKURA = "sakura.glb"

        val ANIMATION_FILES = listOf(
            "walk.glb",
            "sprint.glb",
            "ninja-jump-start.glb",
            "ninja-jump-land.glb",
            "slide-start.glb",
            "slide-end.glb",
            "sword-attack.glb",
            "sword-dash.glb",
            "sword-heavy-combo.glb",
            "sword-slash-2.glb",
            "sword-slash-3.glb"
        )

        /**
         * Encodes a repo-relative path like JS `encodeURI` so spaces and special characters
         * (e.g. `"Katana by Pichuliru - 15A7InejC7.glb"`) become valid jsDelivr URL segments.
         */
        fun encodeUriPath(path: String): String {
            val clean = path.trimStart('/')
            return clean.split('/').joinToString("/") { segment ->
                val sb = StringBuilder(segment.length)
                for (ch in segment.toByteArray(Charsets.UTF_8)) {
                    val b = ch.toInt() and 0xFF
                    val isSafe = (b in 'a'.code..'z'.code) ||
                        (b in 'A'.code..'Z'.code) ||
                        (b in '0'.code..'9'.code) ||
                        b == '-'.code || b == '_'.code || b == '.'.code || b == '~'.code
                    if (isSafe) {
                        sb.append(b.toChar())
                    } else {
                        sb.append('%')
                        sb.append(HEX_CHARS[(b ushr 4) and 0xF])
                        sb.append(HEX_CHARS[b and 0xF])
                    }
                }
                sb.toString()
            }
        }

        private val HEX_CHARS = charArrayOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'A', 'B', 'C', 'D', 'E', 'F')
    }

    init {
        scope.launch {
            _uiState.value = _uiState.value.copy(
                playerSlotSelection = prefs.getString("slot_player", "AUTO") ?: "AUTO",
                ninjaSlotSelection = prefs.getString("slot_ninja", "AUTO") ?: "AUTO",
                bossSlotSelection = prefs.getString("slot_boss", "AUTO") ?: "AUTO",
                graphicsQuality = GraphicsQuality.entries.firstOrNull {
                    it.name == prefs.getString("graphics_quality", GraphicsQuality.HIGH.name)
                } ?: GraphicsQuality.HIGH
            )
            refreshAssetsInternal()
        }
    }

    fun refreshAssetsAsync() {
        if (_uiState.value.isRefreshing) return
        scope.launch {
            refreshAssetsInternal()
        }
    }

    private fun refreshAssetsInternal() {
        if (_uiState.value.isRefreshing) return
        _uiState.value = _uiState.value.copy(
            isRefreshing = true,
            statusText = "Querying GitHub API ($REPO_NAME)..."
        )
        try {
            val entries = discoverGlbFiles(API_ROOT)
            if (entries.isNotEmpty()) {
                saveCachedManifest(entries)
                _uiState.value = _uiState.value.copy(
                    discoveredGlbs = entries,
                    offlineFallback = false,
                    statusText = "Found ${entries.size} .glb assets — loading via jsDelivr..."
                )
                loadKnownAndSelectedAssets(entries)
            } else {
                val cached = loadCachedManifest()
                _uiState.value = _uiState.value.copy(
                    isRefreshing = false,
                    offlineFallback = true,
                    discoveredGlbs = cached,
                    statusText = if (cached.isNotEmpty()) "Offline cache active (${cached.size} assets)" else "Using high-detail procedural fallback"
                )
                if (cached.isNotEmpty()) loadKnownAndSelectedAssets(cached)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Asset discovery error: ${t.message}")
            val cached = loadCachedManifest()
            _uiState.value = _uiState.value.copy(
                isRefreshing = false,
                offlineFallback = true,
                discoveredGlbs = cached,
                statusText = "Offline safe fallback active"
            )
            if (cached.isNotEmpty()) loadKnownAndSelectedAssets(cached)
        }
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        prefs.edit().putString("graphics_quality", quality.name).apply()
        _uiState.value = _uiState.value.copy(graphicsQuality = quality)
    }

    fun setCharacterSlot(role: CharacterAssetRole, selection: String) {
        val key = when (role) {
            CharacterAssetRole.PLAYER -> "slot_player"
            CharacterAssetRole.NINJA -> "slot_ninja"
            CharacterAssetRole.BOSS -> "slot_boss"
        }
        prefs.edit().putString(key, selection).apply()
        _uiState.value = when (role) {
            CharacterAssetRole.PLAYER -> _uiState.value.copy(playerSlotSelection = selection)
            CharacterAssetRole.NINJA -> _uiState.value.copy(ninjaSlotSelection = selection)
            CharacterAssetRole.BOSS -> _uiState.value.copy(bossSlotSelection = selection)
        }
        // Fetch if user chose a new .glb not yet parsed
        val entry = _uiState.value.discoveredGlbs.firstOrNull {
            it.path.equals(selection, ignoreCase = true) || it.name.equals(selection, ignoreCase = true)
        }
        if (entry != null && !parsedModels.containsKey(entry.name.lowercase())) {
            scope.launch {
                fetchAndParseGlb(entry)
                assetVersion++
            }
        } else {
            assetVersion++
        }
    }

    fun getKatanaModel(): ParsedGlbModel? = findParsedByName(FILE_KATANA)
    fun getSakuraModel(): ParsedGlbModel? = findParsedByName(FILE_SAKURA)

    fun getCharacterModel(role: CharacterAssetRole): ParsedGlbModel? {
        val sel = when (role) {
            CharacterAssetRole.PLAYER -> _uiState.value.playerSlotSelection
            CharacterAssetRole.NINJA -> _uiState.value.ninjaSlotSelection
            CharacterAssetRole.BOSS -> _uiState.value.bossSlotSelection
        }
        if (sel == "PROCEDURAL") return null
        val targetName = if (sel == "AUTO") role.autoFileName else sel
        return findParsedByName(targetName)?.takeIf { it.subMeshes.isNotEmpty() }
    }

    fun getAnimationForState(state: CombatAnimState): GlbAnimationClip? {
        val fileKey = when (state) {
            CombatAnimState.RUN, CombatAnimState.LOCK_STRAFE -> "walk.glb"
            CombatAnimState.SPRINT -> "sprint.glb"
            CombatAnimState.JUMP_FLIP -> "ninja-jump-start.glb"
            CombatAnimState.STEP_DODGE -> "slide-start.glb"
            CombatAnimState.LIGHT_SLASH_1 -> "sword-attack.glb"
            CombatAnimState.LIGHT_SLASH_2 -> "sword-slash-2.glb"
            CombatAnimState.LIGHT_SLASH_3, CombatAnimState.LIGHT_SLASH_4 -> "sword-slash-3.glb"
            CombatAnimState.HEAVY_THRUST, CombatAnimState.OVERHEAD_CLEAVE,
            CombatAnimState.CRIMSON_BLOSSOM_LEAP -> "sword-heavy-combo.glb"
            CombatAnimState.EXECUTING_DEATHBLOW -> "sword-dash.glb"
            else -> return null
        }
        return animationClips[fileKey]
    }

    private fun findParsedByName(nameOrPath: String): ParsedGlbModel? {
        val lower = nameOrPath.lowercase()
        return parsedModels[lower] ?: parsedModels.entries.firstOrNull {
            it.key.endsWith("/$lower") || it.key == lower.substringAfterLast('/')
        }?.value
    }

    private fun discoverGlbFiles(apiUrl: String): List<GitHubGlbEntry> {
        val out = ArrayList<GitHubGlbEntry>()
        val req = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "RoninOfTheAsh-Android")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val arr = MiniJson.parseArray(body) ?: return emptyList()
            for (item in arr) {
                val obj = item as? MiniJson.Obj ?: continue
                val type = obj.strOrNull("type") ?: continue
                val name = obj.strOrNull("name") ?: continue
                val path = obj.strOrNull("path") ?: name
                if (type == "file" && name.endsWith(".glb", ignoreCase = true)) {
                    val encoded = encodeUriPath(path)
                    out.add(
                        GitHubGlbEntry(
                            name = name,
                            path = path,
                            sizeBytes = obj.int("size", 0).toLong(),
                            cdnUrl = "$CDN_ROOT$encoded"
                        )
                    )
                } else if (type == "dir") {
                    val subUrl = "$API_ROOT${encodeUriPath(path)}"
                    out.addAll(discoverGlbFiles(subUrl))
                }
            }
        }
        return out
    }

    private fun loadKnownAndSelectedAssets(entries: List<GitHubGlbEntry>) {
        val wantedNames = LinkedHashSet<String>().apply {
            add(FILE_KATANA.lowercase())
            add(FILE_SAKURA.lowercase())
            ANIMATION_FILES.forEach { add(it.lowercase()) }
            CharacterAssetRole.entries.forEach { role ->
                add(role.autoFileName.lowercase())
            }
            listOf(
                _uiState.value.playerSlotSelection,
                _uiState.value.ninjaSlotSelection,
                _uiState.value.bossSlotSelection
            ).filter { it != "AUTO" && it != "PROCEDURAL" }.forEach { add(it.lowercase()) }
        }

        val toLoad = entries.filter { entry ->
            entry.name.lowercase() in wantedNames || entry.path.lowercase() in wantedNames
        }

        var loaded = 0
        _uiState.value = _uiState.value.copy(totalTargetCount = toLoad.size, loadedCount = 0)

        for (entry in toLoad) {
            fetchAndParseGlb(entry)
            loaded++
            _uiState.value = _uiState.value.copy(
                loadedCount = loaded,
                katanaLoaded = getKatanaModel() != null,
                sakuraLoaded = getSakuraModel() != null,
                loadedAnimationsCount = animationClips.size,
                statusText = "Loaded $loaded / ${toLoad.size} GitHub 3D assets"
            )
            assetVersion++
        }

        _uiState.value = _uiState.value.copy(
            isRefreshing = false,
            katanaLoaded = getKatanaModel() != null,
            sakuraLoaded = getSakuraModel() != null,
            loadedAnimationsCount = animationClips.size,
            statusText = "Ready: ${animationClips.size} animations • Katana ${if (getKatanaModel() != null) "✓" else "fallback"} • Sakura ${if (getSakuraModel() != null) "✓" else "fallback"}"
        )
    }

    private fun fetchAndParseGlb(entry: GitHubGlbEntry) {
        val bytes = readOrDownloadBytes(entry) ?: return
        val parsed = GlbLoader.parse(entry.name, bytes) ?: return
        val key = entry.name.lowercase()
        parsedModels[key] = parsed
        parsedModels[entry.path.lowercase()] = parsed
        val firstClip = parsed.animations.firstOrNull()
        if (firstClip != null) {
            animationClips[key] = firstClip
        }
    }

    private fun readOrDownloadBytes(entry: GitHubGlbEntry): ByteArray? {
        val cacheFile = File(cacheDir, sha256Short(entry.path) + ".glb")
        if (cacheFile.exists() && cacheFile.length() > 32) {
            return runCatching { cacheFile.readBytes() }.getOrNull()
        }
        return try {
            val req = Request.Builder()
                .url(entry.cdnUrl)
                .header("User-Agent", "RoninOfTheAsh-Android")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val data = resp.body?.bytes() ?: return null
                if (data.size > 20) {
                    runCatching { cacheFile.writeBytes(data) }
                    data
                } else null
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed downloading ${entry.cdnUrl}: ${t.message}")
            null
        }
    }

    private fun saveCachedManifest(entries: List<GitHubGlbEntry>) {
        val file = File(cacheDir, "manifest_v1.txt")
        val text = entries.joinToString("\n") { "${it.name}|${it.path}|${it.sizeBytes}|${it.cdnUrl}" }
        runCatching { file.writeText(text) }
    }

    private fun loadCachedManifest(): List<GitHubGlbEntry> {
        val file = File(cacheDir, "manifest_v1.txt")
        if (!file.exists()) return emptyList()
        return runCatching {
            file.readLines().mapNotNull { line ->
                val p = line.split('|')
                if (p.size >= 4) GitHubGlbEntry(p[0], p[1], p[2].toLongOrNull() ?: 0L, p[3]) else null
            }
        }.getOrDefault(emptyList())
    }

    private fun sha256Short(s: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
