package studio.retype.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import studio.retype.pdf.PageRenderer
import studio.retype.pdf.PdfSession
import studio.retype.pdf.PasswordRequiredException
import studio.retype.pdf.SampleDocument
import studio.retype.ui.theme.ThemeMode
import java.io.File
import java.security.MessageDigest

@Immutable
data class RecentDoc(
    val id: String,
    val uri: String?,          // null for the bundled sample
    val name: String,
    val pageCount: Int,
    val sizeBytes: Long,
    val openedAt: Long,
    val edits: Int,
    val canWriteBack: Boolean,
)

/** Recents, workspaces and preferences. Everything stays on the device. */
class Library(private val context: Context) {
    private val prefs = context.getSharedPreferences("retype", Context.MODE_PRIVATE)
    private val root = File(context.filesDir, "workspaces")
    private val thumbs = File(context.cacheDir, "thumbs")

    private val _recents = MutableStateFlow(readRecents())
    val recents: StateFlow<List<RecentDoc>> = _recents.asStateFlow()

    private val _onboarded = MutableStateFlow(prefs.getBoolean("onboarded", false))
    val onboarded: StateFlow<Boolean> = _onboarded.asStateFlow()

    private val _theme = MutableStateFlow(ThemeMode.entries[prefs.getInt("theme", 0)])
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _haptics = MutableStateFlow(prefs.getBoolean("haptics", true))
    private val _strict = MutableStateFlow(prefs.getBoolean("strict", true))
    /** Strict format: never let an edit silently change font, width or alignment. */
    val strict: StateFlow<Boolean> = _strict
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()

    fun setOnboarded() { prefs.edit().putBoolean("onboarded", true).apply(); _onboarded.value = true }
    fun setTheme(m: ThemeMode) { prefs.edit().putInt("theme", m.ordinal).apply(); _theme.value = m }
    fun setStrict(on: Boolean) { prefs.edit().putBoolean("strict", on).apply(); _strict.value = on }
    fun setHaptics(on: Boolean) { prefs.edit().putBoolean("haptics", on).apply(); _haptics.value = on }

    fun workDir(id: String) = File(root, id)

    fun find(id: String) = _recents.value.firstOrNull { it.id == id }

    /** Imports a document from a content Uri and returns its workspace id. */
    fun import(uri: Uri): String {
        var canWrite = false
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            canWrite = true
        }.onFailure { runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }

        var name = "Document.pdf"; var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        val id = hash("$uri|$size")
        val dir = workDir(id)
        // A changed source file (same uri, different size) gets a fresh workspace via the hash.
        try {
            PdfSession.open(dir) { context.contentResolver.openInputStream(uri) }.use { s ->
                upsert(RecentDoc(id, uri.toString(), name, s.pageCount, if (size > 0) size else s.originalFile.length(), System.currentTimeMillis(), s.version, canWrite))
            }
        } catch (e: PasswordRequiredException) {
            // Locked: keep it in the library; the editor asks for the password.
            upsert(RecentDoc(id, uri.toString(), name, 0, if (size > 0) size else File(dir, "v0.pdf").length(), System.currentTimeMillis(), 0, canWrite))
        }
        return id
    }

    fun importSample(): String {
        val id = "sample-invoice"
        val dir = workDir(id)
        if (!File(dir, "v0.pdf").exists()) {
            dir.mkdirs()
            SampleDocument.create(File(dir, "v0.pdf"))
        }
        PdfSession.open(dir) { null }.use { s ->
            upsert(RecentDoc(id, null, "Northwind – Invoice.pdf", s.pageCount, s.originalFile.length(), System.currentTimeMillis(), s.version, false))
        }
        return id
    }

    /** Builds a brand-new document (combine, images → PDF) into its own workspace. */
    fun create(name: String, build: (File) -> Unit): String {
        val id = hash("new|$name|${System.nanoTime()}")
        val dir = workDir(id)
        dir.mkdirs()
        try { build(File(dir, "v0.pdf")) } catch (e: Throwable) { dir.deleteRecursively(); throw e }
        PdfSession.open(dir) { null }.use { s ->
            upsert(RecentDoc(id, null, name, s.pageCount, s.originalFile.length(), System.currentTimeMillis(), 0, false))
        }
        return id
    }

    fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "Document.pdf"

    fun touch(id: String, pageCount: Int, edits: Int) {
        val d = find(id) ?: return
        upsert(d.copy(openedAt = System.currentTimeMillis(), pageCount = pageCount, edits = edits))
    }

    fun remove(id: String) {
        _recents.value = _recents.value.filterNot { it.id == id }
        writeRecents()
        workDir(id).deleteRecursively()
        thumbs.listFiles()?.filter { it.name.startsWith("$id-") }?.forEach { it.delete() }
    }

    /** Cached first-page thumbnail of the latest version. */
    fun thumbnail(id: String, widthPx: Int = 480): Bitmap? {
        val dir = workDir(id)
        val version = runCatching { JSONObject(File(dir, "meta.json").readText()).getInt("current") }.getOrDefault(0)
        val f = File(thumbs, "$id-v$version.png")
        if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { return it }
        val pdf = File(dir, "v$version.pdf").takeIf { it.exists() } ?: File(dir, "v0.pdf")
        if (!pdf.exists()) return null
        return runCatching {
            PageRenderer(pdf).use { r ->
                val bmp = r.render(0, widthPx)
                thumbs.mkdirs()
                thumbs.listFiles()?.filter { it.name.startsWith("$id-") }?.forEach { it.delete() }
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                bmp
            }
        }.getOrNull()
    }

    private fun upsert(d: RecentDoc) {
        _recents.value = (listOf(d) + _recents.value.filterNot { it.id == d.id }).sortedByDescending { it.openedAt }
        writeRecents()
    }

    private fun readRecents(): List<RecentDoc> = runCatching {
        val arr = JSONArray(prefs.getString("recents", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            RecentDoc(
                id = o.getString("id"),
                uri = o.optString("uri").ifBlank { null },
                name = o.getString("name"),
                pageCount = o.optInt("pages"),
                sizeBytes = o.optLong("size"),
                openedAt = o.optLong("opened"),
                edits = o.optInt("edits"),
                canWriteBack = o.optBoolean("write"),
            )
        }.filter { File(root, it.id).exists() }
    }.getOrDefault(emptyList())

    private fun writeRecents() {
        val arr = JSONArray()
        _recents.value.forEach {
            arr.put(JSONObject().put("id", it.id).put("uri", it.uri ?: "").put("name", it.name).put("pages", it.pageCount)
                .put("size", it.sizeBytes).put("opened", it.openedAt).put("edits", it.edits).put("write", it.canWriteBack))
        }
        prefs.edit().putString("recents", arr.toString()).apply()
    }

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
}
