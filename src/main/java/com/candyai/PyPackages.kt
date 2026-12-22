package com.candyai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Which Python libraries a jar needs, worked out from its imports and requirements.txt against Pyodide's list. No Android, so it can be tested. */
internal object PyDeps {
    class Pkg(val name: String, val file: String, val sha256: String, val depends: List<String>, val imports: List<String>)

    fun norm(n: String) = n.trim().lowercase().replace('_', '-').replace('.', '-')

    private val IMPORT = Regex("^\\s*import\\s+(.+)$")
    private val FROM = Regex("^\\s*from\\s+([A-Za-z_]\\w*)(?:\\.\\w+)*\\s+import\\b")
    private val REQ = Regex("^\\s*([A-Za-z0-9][A-Za-z0-9_.\\-]*)")

    /** Top-level module names imported by the Python files. */
    fun imports(files: List<JarFile>): Set<String> {
        val out = LinkedHashSet<String>()
        for (f in files) {
            if (!f.path.lowercase().endsWith(".py")) continue
            for (raw in f.content.lineSequence()) {
                val line = raw.substringBefore('#')
                FROM.find(line)?.let { out.add(it.groupValues[1]) }
                IMPORT.find(line)?.let { m ->
                    for (part in m.groupValues[1].split(',')) {
                        val top = part.trim().substringBefore(' ').substringBefore('.')
                        if (top.isNotEmpty() && top.all { it.isLetterOrDigit() || it == '_' }) out.add(top)
                    }
                }
            }
        }
        return out
    }

    /** Names listed in requirements.txt files. */
    fun requirements(files: List<JarFile>): Set<String> {
        val out = LinkedHashSet<String>()
        for (f in files) {
            if (!f.path.lowercase().substringAfterLast('/').startsWith("requirements") || !f.path.lowercase().endsWith(".txt")) continue
            for (raw in f.content.lineSequence()) {
                val line = raw.substringBefore('#').trim()
                if (line.startsWith("-")) continue
                REQ.find(line)?.let { out.add(norm(it.groupValues[1])) }
            }
        }
        return out
    }

    /** Modules the jar defines itself (its own files and folders): those are never downloaded. */
    fun localModules(files: List<JarFile>): Set<String> = files.flatMap { f ->
        val parts = f.path.split('/')
        parts.dropLast(1) + listOfNotNull(parts.last().takeIf { it.endsWith(".py") }?.removeSuffix(".py"))
    }.toSet()

    /** The packages (with what they depend on) that the jar needs from [lock] (keys are normalised names). */
    fun needed(files: List<JarFile>, lock: Map<String, Pkg>): List<String> {
        val byImport = HashMap<String, String>()
        for ((key, p) in lock) for (i in p.imports) byImport.putIfAbsent(i.substringBefore('.'), key)
        val local = localModules(files)
        val start = LinkedHashSet<String>()
        for (i in imports(files)) if (i !in local) byImport[i]?.let { start.add(it) }
        for (r in requirements(files)) if (r in lock) start.add(r)
        val out = LinkedHashSet<String>()
        val queue = ArrayDeque(start)
        while (queue.isNotEmpty()) {
            val k = queue.removeFirst()
            val p = lock[k] ?: continue
            if (!out.add(k)) continue
            for (d in p.depends) queue.add(norm(d))
        }
        return out.toList()
    }
}

/**
 * Downloads Pyodide libraries (numpy, pandas, matplotlib and the rest of Pyodide's list) when a program needs them, after the person agreed.
 * They come from Pyodide's official CDN, are checked against the SHA-256 in the bundled list, and stay on the phone; Python itself still has no network.
 */
internal object PyPackages {
    private const val BASE = "https://cdn.jsdelivr.net/pyodide/v314.0.8/full/"
    @Volatile private var lockCache: Map<String, PyDeps.Pkg>? = null

    fun dir(ctx: Context) = File(ctx.filesDir, "pypkgs").apply { mkdirs() }

    fun lock(ctx: Context): Map<String, PyDeps.Pkg> = lockCache ?: try {
        val o = JSONObject(ctx.assets.open("pyodide/pyodide-lock.json").bufferedReader().use { it.readText() }).getJSONObject("packages")
        val map = HashMap<String, PyDeps.Pkg>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val p = o.getJSONObject(k)
            fun list(name: String) = p.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            map[PyDeps.norm(k)] = PyDeps.Pkg(k, p.getString("file_name"), p.getString("sha256"), list("depends"), list("imports"))
        }
        map.also { lockCache = it }
    } catch (_: Exception) { emptyMap() }

    fun needed(ctx: Context, files: List<JarFile>): List<String> = PyDeps.needed(files, lock(ctx))

    fun has(ctx: Context, name: String): Boolean = lock(ctx)[name]?.let { File(dir(ctx), it.file).exists() } == true

    /** The libraries the jar needs that are not on the phone yet. */
    suspend fun missing(ctx: Context, files: List<JarFile>): List<String> = withContext(Dispatchers.IO) { needed(ctx, files).filter { !has(ctx, it) } }

    /** The cached wheel called [fileName], only if it is one of the listed packages. */
    fun cached(ctx: Context, fileName: String): File? =
        if (lock(ctx).values.any { it.file == fileName }) File(dir(ctx), fileName).takeIf { it.exists() } else null

    private fun open(file: String, method: String) = (URL(BASE + file).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15000
        readTimeout = 60000
    }

    /** Total download size in bytes of [names] (0 when the server does not say). */
    suspend fun size(ctx: Context, names: List<String>): Long = withContext(Dispatchers.IO) {
        var total = 0L
        for (n in names) {
            val p = lock(ctx)[n] ?: continue
            val c = try { open(p.file, "HEAD") } catch (_: Exception) { continue }
            try { if (c.responseCode == 200) total += c.contentLengthLong.coerceAtLeast(0) } catch (_: Exception) { } finally { c.disconnect() }
        }
        total
    }

    suspend fun download(ctx: Context, names: List<String>, onProgress: (Int, String) -> Unit) = withContext(Dispatchers.IO) {
        for ((i, n) in names.withIndex()) {
            val p = lock(ctx)[n] ?: continue
            val dst = File(dir(ctx), p.file)
            if (dst.exists()) continue
            withContext(Dispatchers.Main) { onProgress(i + 1, p.name) }
            val tmp = File(dir(ctx), p.file + ".part")
            val c = open(p.file, "GET")
            try {
                if (c.responseCode != 200) throw IOException("http_" + c.responseCode)
                val digest = MessageDigest.getInstance("SHA-256")
                c.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = input.read(buf)
                            if (r < 0) break
                            digest.update(buf, 0, r)
                            out.write(buf, 0, r)
                        }
                    }
                }
                val got = digest.digest().joinToString("") { "%02x".format(it) }
                if (!got.equals(p.sha256, ignoreCase = true)) throw IOException("integrity")
                if (!tmp.renameTo(dst)) throw IOException("save")
            } finally {
                tmp.delete()
                c.disconnect()
            }
        }
    }

    fun cachedBytes(ctx: Context): Long = dir(ctx).listFiles()?.sumOf { it.length() } ?: 0L
    fun clear(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }
}
