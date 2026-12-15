package studio.retype.ui

import studio.retype.ui.screens.render
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import studio.retype.RetypeApplication
import studio.retype.data.Library
import studio.retype.pdf.PdfEditException
import studio.retype.pdf.PdfSession
import android.graphics.ImageDecoder
import studio.retype.ui.theme.ThemeMode

sealed interface Route {
    data object Onboarding : Route
    data object Library : Route
    data class Editor(val docId: String) : Route
    data class Compare(val docId: String, val page: Int) : Route
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val library: Library = (app as RetypeApplication).library

    val recents = library.recents
    val theme = library.theme
    val haptics = library.haptics
    val strict = library.strict
    fun setStrict(on: Boolean) = library.setStrict(on)

    private val _stack = MutableStateFlow(listOf(if (library.onboarded.value) Route.Library else Route.Onboarding))
    val stack = _stack.asStateFlow()

    private val _importing = MutableStateFlow(false)
    val importing = _importing.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun push(r: Route) { _stack.value = _stack.value + r }
    fun pop(): Boolean {
        if (_stack.value.size <= 1) return false
        _stack.value = _stack.value.dropLast(1); return true
    }

    fun finishOnboarding(trySample: Boolean) {
        library.setOnboarded()
        _stack.value = listOf(Route.Library)
        if (trySample) openSample()
    }

    fun openRecent(id: String) {
        if (_stack.value.lastOrNull() is Route.Editor) return
        _stack.value = _stack.value + Route.Editor(id)
    }

    fun openUri(uri: Uri) = import { library.import(uri) }
    fun openSample() = import { library.importSample() }

    /** Merges the picked PDFs, in the order picked, into a new document. */
    fun combine(uris: List<Uri>) {
        if (uris.size < 2) { _messages.tryEmit("Pick two or more PDFs to combine."); return }
        import {
            val ctx = getApplication<Application>()
            library.create("Combined (${uris.size} files).pdf") { out ->
                PdfSession.combine(uris.map { u -> library.displayName(u) to { ctx.contentResolver.openInputStream(u) } }, out)
            }
        }
    }

    /** Turns photos / scans into a PDF, one page each. */
    fun imagesToPdf(uris: List<Uri>) {
        if (uris.isEmpty()) return
        import {
            val ctx = getApplication<Application>()
            library.create(if (uris.size == 1) "Image.pdf" else "Images (${uris.size}).pdf") { out ->
                PdfSession.imagesToPdf(uris.map { u -> { decodeScaled(ctx, u, 2400) } }, out)
            }
        }
    }

    private val _scanning = kotlinx.coroutines.flow.MutableStateFlow(false)
    val scanning: kotlinx.coroutines.flow.StateFlow<Boolean> = _scanning

    /** Straightens + filters each scanned page, optionally reads its text, and opens the new PDF. */
    fun scanToPdf(pages: List<studio.retype.ui.screens.ScanPage>, ocr: Boolean, onDone: () -> Unit) {
        if (pages.isEmpty() || _scanning.value) return
        _scanning.value = true
        val stamp = java.text.SimpleDateFormat("d MMM yyyy, HH.mm", java.util.Locale.getDefault()).format(java.util.Date())
        import {
            try {
                library.create("Scan $stamp.pdf") { out ->
                    PdfSession.imagesToPdf(pages.map { p -> { p.render() } }, out, if (ocr) studio.retype.pdf.Ocr::lines else null)
                }
            } finally {
                _scanning.value = false
                viewModelScope.launch { onDone() }
            }
        }
    }

    private fun decodeScaled(ctx: Application, uri: Uri, maxSide: Int): Bitmap? = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
                val s = minOf(1f, maxSide.toFloat() / maxOf(info.size.width, info.size.height))
                dec.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            ctx.contentResolver.openInputStream(uri)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
    }.getOrNull()

    private fun import(block: () -> String) {
        if (_importing.value) return
        viewModelScope.launch {
            _importing.value = true
            try {
                val id = withContext(Dispatchers.IO) { block() }
                // Replace any open editor so "open with" from another app lands cleanly.
                _stack.value = _stack.value.filter { it is Route.Library || it is Route.Onboarding }
                    .map { if (it is Route.Onboarding) Route.Library else it }
                    .distinct() + Route.Editor(id)
            } catch (e: PdfEditException) {
                _messages.tryEmit(e.message ?: "Couldn't open that file.")
            } catch (e: Exception) {
                _messages.tryEmit("Couldn't open that file.")
            } finally {
                _importing.value = false
            }
        }
    }

    fun remove(id: String) = viewModelScope.launch(Dispatchers.IO) { library.remove(id) }

    suspend fun thumbnail(id: String): Bitmap? = withContext(Dispatchers.IO) { library.thumbnail(id) }

    fun setTheme(m: ThemeMode) = library.setTheme(m)
    fun setHaptics(on: Boolean) = library.setHaptics(on)
}
