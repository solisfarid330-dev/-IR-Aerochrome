package dev.iraerochrome

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.exifinterface.media.ExifInterface
import dev.iraerochrome.raw.LibRawDecoder
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private lateinit var details: TextView
    private lateinit var gallery: GridLayout
    private lateinit var galleryDirectory: File
    private var selectedFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        galleryDirectory = File(filesDir, "gallery").apply { mkdirs() }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(16))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "IR-Aerochrome"
            textSize = 26f
        }
        val subtitle = TextView(this).apply {
            text = "Ricoh GXR S10 · DNG, JPEG & PNG"
            textSize = 14f
        }
        val importButton = Button(this).apply {
            text = "Import images"
            setOnClickListener { openImagePicker() }
        }
        status = TextView(this).apply {
            text = "Import DNG, JPEG or PNG images to begin."
            textSize = 14f
            setPadding(0, dp(8), 0, dp(8))
        }
        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Selected image preview"
            visibility = View.GONE
        }
        details = TextView(this).apply {
            textSize = 13f
            setPadding(0, dp(8), 0, dp(16))
        }
        val galleryTitle = TextView(this).apply {
            text = "Gallery"
            textSize = 20f
            setPadding(0, dp(8), 0, dp(8))
        }
        gallery = GridLayout(this).apply {
            columnCount = 3
            useDefaultMargins = true
        }

        content.addView(title)
        content.addView(subtitle)
        content.addView(importButton)
        content.addView(status)
        content.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        content.addView(details)
        content.addView(galleryTitle)
        content.addView(gallery)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        refreshGallery()
    }

    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "image/jpeg", "image/png", "image/x-adobe-dng", "image/dng",
                "application/octet-stream"
            ))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    @Deprecated("Uses ACTION_OPEN_DOCUMENT for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
        }
        if (uris.isEmpty()) data.data?.let(uris::add)
        if (uris.isEmpty()) return

        status.text = "Importing ${uris.size} image(s)…"
        executor.execute {
            var imported = 0
            var skipped = 0
            uris.forEach { uri ->
                try {
                    val name = queryDisplayName(uri) ?: "image"
                    if (!isSupported(name, uri)) {
                        skipped++
                    } else {
                        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val safeName = name.substringBeforeLast('.', name)
                            .replace(Regex("[^A-Za-z0-9._-]"), "_")
                            .take(70)
                        val destination = File(galleryDirectory, "${safeName}_${UUID.randomUUID()}.$extension")
                        contentResolver.openInputStream(uri)?.use { input ->
                            destination.outputStream().use { output -> input.copyTo(output) }
                        } ?: error("Unable to read $name")
                        imported++
                    }
                } catch (_: Exception) {
                    skipped++
                }
            }
            runOnUiThread {
                status.text = "Imported $imported image(s)" +
                    if (skipped > 0) " · skipped $skipped unsupported/unreadable file(s)." else "."
                refreshGallery()
            }
        }
    }

    private fun isSupported(name: String, uri: Uri): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in setOf("dng", "jpg", "jpeg", "png")) return true
        val mime = contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
        return mime in setOf("image/jpeg", "image/png", "image/x-adobe-dng", "image/dng")
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return uri.lastPathSegment
    }

    private fun refreshGallery() {
        gallery.removeAllViews()
        val files = galleryDirectory.listFiles()
            ?.filter { it.isFile && isSupported(it.name, Uri.EMPTY) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        if (files.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Your imported images will appear here."
                textSize = 14f
            }
            gallery.addView(empty)
            return
        }
        val screenWidth = resources.displayMetrics.widthPixels - dp(40)
        val cellWidth = max(dp(96), screenWidth / 3 - dp(12))
        files.forEach { file ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(3), dp(3), dp(3), dp(8))
                setOnClickListener { showImage(file) }
            }
            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(cellWidth, dp(104))
                contentDescription = file.name
            }
            executor.execute {
                val bitmap = createThumbnail(file)
                runOnUiThread {
                    if (bitmap != null && thumb.parent != null) thumb.setImageBitmap(bitmap)
                }
            }
            val label = TextView(this).apply {
                text = file.name.substringBeforeLast('.')
                textSize = 11f
                maxLines = 2
                gravity = Gravity.CENTER
            }
            cell.addView(thumb)
            cell.addView(label, LinearLayout.LayoutParams(cellWidth, ViewGroup.LayoutParams.WRAP_CONTENT))
            gallery.addView(cell, GridLayout.LayoutParams().apply {
                width = cellWidth
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
    }

    private fun createThumbnail(file: File): Bitmap? {
        return try {
            if (file.extension.equals("dng", true)) {
                LibRawDecoder.nativeDecodeToBitmap(file.absolutePath)?.let { source ->
                    val ratio = minOf(1f, 320f / max(source.width, source.height))
                    Bitmap.createScaledBitmap(source,
                        (source.width * ratio).toInt().coerceAtLeast(1),
                        (source.height * ratio).toInt().coerceAtLeast(1), true)
                }
            } else {
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(file.absolutePath, options)
            }
        } catch (_: Exception) { null }
    }

    private fun showImage(file: File) {
        selectedFile = file
        status.text = "Loading ${file.name}…"
        executor.execute {
            try {
                val bitmap = if (file.extension.equals("dng", true)) {
                    LibRawDecoder.nativeDecodeToBitmap(file.absolutePath)
                } else {
                    BitmapFactory.decodeFile(file.absolutePath)
                } ?: error("This image could not be decoded.")
                val info = readImageInfo(file, bitmap.width, bitmap.height)
                runOnUiThread {
                    if (selectedFile != file) return@runOnUiThread
                    preview.setImageBitmap(bitmap)
                    preview.visibility = View.VISIBLE
                    details.text = info
                    status.text = "Image ready."
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Could not open image: ${e.message ?: "decode error"}" }
            }
        }
    }

    private fun readImageInfo(file: File, width: Int, height: Int): String {
        var camera = "Not recorded"
        var captured = "Not recorded"
        try {
            val exif = ExifInterface(file)
            val make = exif.getAttribute(ExifInterface.TAG_MAKE)
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)
            camera = listOfNotNull(make?.takeIf { it.isNotBlank() }, model?.takeIf { it.isNotBlank() })
                .joinToString(" ").ifBlank { "Not recorded" }
            captured = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                ?: "Not recorded"
        } catch (_: Exception) { }
        val size = when {
            file.length() >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", file.length() / 1048576.0)
            else -> String.format(Locale.US, "%.1f KB", file.length() / 1024.0)
        }
        return "File: ${file.name}\nDimensions: $width × $height\nSize: $size\nCaptured: $captured\nCamera: $camera"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    companion object { private const val REQUEST_IMPORT = 1001 }
}
