package studio.retype

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import studio.retype.data.Library

class RetypeApplication : Application() {
    lateinit var library: Library
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
        library = Library(this)
    }
}
