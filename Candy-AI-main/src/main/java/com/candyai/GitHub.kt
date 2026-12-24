package com.candyai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts a small secret (the GitHub token) with a key that never leaves the phone's keystore. */
internal object SecretBox {
    private const val ALIAS = "candy_secret_box"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
        )
        return g.generateKey()
    }

    fun seal(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun open(sealed: String): String? = try {
        val raw = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    } catch (_: Exception) { null }
}

/** The GitHub token (encrypted, on this phone only; it never goes to Candy's server) and what was used last for each jar. */
internal object GitHubStore {
    private fun p(ctx: Context) = ctx.getSharedPreferences("github", Context.MODE_PRIVATE)
    fun token(ctx: Context): String? = p(ctx).getString("tok", null)?.let { SecretBox.open(it) }
    fun login(ctx: Context): String = p(ctx).getString("login", "") ?: ""
    fun connected(ctx: Context) = token(ctx) != null
    fun save(ctx: Context, token: String, login: String) { p(ctx).edit().putString("tok", SecretBox.seal(token)).putString("login", login).apply() }
    fun disconnect(ctx: Context) { p(ctx).edit().clear().apply() }
    /** "owner/repo|branch|folder" last used for a jar (or for imports, id "import"). */
    fun last(ctx: Context, jarId: String): List<String> = (p(ctx).getString("last_$jarId", "") ?: "").split('|').let { if (it.size == 3) it else listOf("", "main", "") }
    fun setLast(ctx: Context, jarId: String, repo: String, branch: String, folder: String) { p(ctx).edit().putString("last_$jarId", "$repo|$branch|$folder").apply() }
}

/** The parts of syncing a jar with a GitHub repository that need no network: reading the repo name, choosing which files to bring in, building the commit's tree. */
internal object GitHubLogic {
    class Bad(val why: String) : Exception(why)
    class Item(val path: String, val sha: String, val size: Int)
    class Picked(val items: List<Item>, val skipped: Int, val truncated: Boolean)

    private val REPO = Regex("^(?:https?://(?:www\\.)?github\\.com/)?([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\\.git)?(?:[/#?].*)?$")

    /** "owner/name", or a github.com link to it, as (owner, name); null when it is neither. */
    fun parseRepo(input: String): Pair<String, String>? {
        val m = REPO.matchEntire(input.trim()) ?: return null
        val (o, r) = m.destructured
        if (o == "." || o == ".." || r == "." || r == "..") return null
        return o to r
    }

    /** A folder like "src/app" with no slashes around it; "" for the repo root; null when it has ".." or odd characters. */
    fun cleanFolder(input: String): String? {
        val f = input.trim().replace('\\', '/').trim('/')
        if (f.isEmpty()) return ""
        val parts = f.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." || it.length > 60 } || f.length > 150) return null
        if (!Regex("^[\\p{L}\\p{N}_.\\-@+/ ]+$").matches(f)) return null
        return f
    }

    fun cleanBranch(input: String): String? {
        val b = input.trim().ifEmpty { "main" }
        if (b.length > 100 || b.startsWith("/") || b.endsWith("/") || b.contains("..") || b.contains(' ') || !Regex("^[A-Za-z0-9_./\\-]+$").matches(b)) return null
        return b
    }

    fun join(folder: String, path: String) = if (folder.isEmpty()) path else "$folder/$path"

    /** The entries of a git tree for a commit that writes [files] under [folder]. Files with no content are left out (GitHub does not take them inline). */
    fun treeEntries(files: List<JarFile>, folder: String): JSONArray {
        val a = JSONArray()
        for (f in files) {
            if (f.content.isEmpty()) continue
            a.put(JSONObject().put("path", join(folder, f.path)).put("mode", "100644").put("type", "blob").put("content", f.content))
        }
        return a
    }

    private val SKIP_DIRS = setOf(".git", "node_modules", "build", "dist", "vendor", "__pycache__", ".gradle", ".idea", "Pods", ".next", "target")
    private val BINARY = setOf("png", "jpg", "jpeg", "gif", "webp", "ico", "bmp", "zip", "jar", "apk", "aab", "so", "pdf", "mp3", "mp4", "mov", "wav", "ttf", "otf", "woff", "woff2", "class", "dex", "bin", "exe", "dll", "db", "sqlite", "keystore", "jks", "7z", "gz", "tar", "rar")
    const val MAX_FILES = 60
    const val MAX_BYTES = 200_000

    /** From a repo's recursive tree: the text files under [folder] worth bringing in, with paths relative to the folder. */
    fun pick(tree: JSONObject, folder: String): Picked {
        val arr = tree.optJSONArray("tree") ?: return Picked(emptyList(), 0, false)
        val prefix = if (folder.isEmpty()) "" else "$folder/"
        val out = ArrayList<Item>()
        var skipped = 0
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            if (e.optString("type") != "blob") continue
            val path = e.optString("path")
            if (!path.startsWith(prefix)) continue
            val rel = path.removePrefix(prefix)
            val parts = rel.split('/')
            if (parts.dropLast(1).any { it in SKIP_DIRS }) { skipped++; continue }
            val ext = rel.substringAfterLast('.', "").lowercase()
            val size = e.optInt("size")
            if (ext in BINARY || size > MAX_BYTES || size == 0 || parts.any { it.length > 60 } || rel.length > 120) { skipped++; continue }
            if (out.size >= MAX_FILES) { skipped++; continue }
            out.add(Item(rel, e.optString("sha"), size))
        }
        return Picked(out, skipped, tree.optBoolean("truncated", false))
    }

    /** The text of [bytes], or null when it is not valid UTF-8 text (a binary file). */
    fun utf8OrNull(bytes: ByteArray): String? = try {
        val d = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        val s = d.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        if (s.contains('\u0000')) null else s
    } catch (_: Exception) { null }
}

/** GitHub's REST API with the person's token: one atomic commit for a push, and a recursive read for an import. */
internal object GitHubApi {
    class Err(val code: String, val detail: String = "") : Exception(code)
    class Pulled(val files: Map<String, String>, val skipped: Int, val truncated: Boolean)

    private const val ROOT = "https://api.github.com"
    private fun enc(s: String) = s.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun call(token: String, method: String, path: String, body: JSONObject? = null): JSONObject {
        val conn = URL(ROOT + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("User-Agent", "CandyAI")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = try { JSONObject(text.ifBlank { "{}" }) } catch (_: Exception) { JSONObject() }
            if (code in 200..299) return json
            val msg = json.optString("message")
            throw Err(
                when {
                    code == 401 -> "bad_token"
                    code == 403 && msg.contains("rate", true) -> "rate_limit"
                    code == 403 -> "forbidden"
                    code == 404 -> "not_found"
                    code == 409 && msg.contains("empty", true) -> "empty_repo"
                    code == 409 || code == 422 -> "conflict"
                    else -> "http_$code"
                },
                msg,
            )
        } finally { conn.disconnect() }
    }

    /** Checks the token and returns the account's login. */
    suspend fun whoAmI(token: String): String = withContext(Dispatchers.IO) { call(token, "GET", "/user").getString("login") }

    private fun headCommit(token: String, o: String, r: String, branch: String): Pair<String, String> {
        val ref = call(token, "GET", "/repos/$o/$r/git/ref/heads/${enc(branch)}")
        val sha = ref.getJSONObject("object").getString("sha")
        val tree = call(token, "GET", "/repos/$o/$r/git/commits/$sha").getJSONObject("tree").getString("sha")
        return sha to tree
    }

    /** Writes [files] under [folder] in one commit on [branch] and returns the commit's web address. */
    suspend fun push(token: String, o: String, r: String, branch: String, folder: String, message: String, files: List<JarFile>): String = withContext(Dispatchers.IO) {
        val entries = GitHubLogic.treeEntries(files, folder)
        if (entries.length() == 0) throw Err("nothing")
        val (head, baseTree) = headCommit(token, o, r, branch)
        val tree = call(token, "POST", "/repos/$o/$r/git/trees", JSONObject().put("base_tree", baseTree).put("tree", entries))
        val commit = call(token, "POST", "/repos/$o/$r/git/commits", JSONObject().put("message", message).put("tree", tree.getString("sha")).put("parents", JSONArray().put(head)))
        call(token, "PATCH", "/repos/$o/$r/git/refs/heads/${enc(branch)}", JSONObject().put("sha", commit.getString("sha")))
        commit.optString("html_url")
    }

    /** The text files under [folder] on [branch] (paths relative to the folder). */
    suspend fun pull(token: String, o: String, r: String, branch: String, folder: String): Pulled = withContext(Dispatchers.IO) {
        val (_, rootTree) = headCommit(token, o, r, branch)
        val tree = call(token, "GET", "/repos/$o/$r/git/trees/$rootTree?recursive=1")
        val picked = GitHubLogic.pick(tree, folder)
        val files = LinkedHashMap<String, String>()
        var skipped = picked.skipped
        for (it in picked.items) {
            val blob = call(token, "GET", "/repos/$o/$r/git/blobs/${it.sha}")
            val text = GitHubLogic.utf8OrNull(Base64.decode(blob.optString("content"), Base64.DEFAULT))
            if (text == null) skipped++ else files[it.path] = text
        }
        Pulled(files, skipped, picked.truncated)
    }
}
