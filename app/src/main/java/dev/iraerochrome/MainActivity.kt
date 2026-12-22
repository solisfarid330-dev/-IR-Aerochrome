package dev.iraerochrome

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.iraerochrome.raw.LibRawDecoder
import java.io.File
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val decodeExecutor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var preview: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 32, 24, 24)
        }
        val title = TextView(this).apply {
            text = "IR-Aerochrome"
            textSize = 26f
        }
        val subtitle = TextView(this).apply {
            text = "Ricoh GXR S10 RAW development"
            textSize = 14f
        }
        val openButton = Button(this).apply {
            text = "Open DNG"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, REQUEST_OPEN_DNG)
            }
        }
        status = TextView(this).apply {
            text = "Choose a GXR DNG to test native LibRaw decoding."
            textSize = 14f
        }
        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Decoded RAW preview"
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(openButton)
        root.addView(status)
        root.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
    }

    @Deprecated("Uses the platform document picker for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OPEN_DNG && resultCode == RESULT_OK) {
            data?.data?.let(::decodeSelectedFile)
        }
    }

    private fun decodeSelectedFile(uri: Uri) {
        status.text = "Copying selected file…"
        preview.setImageDrawable(null)
        decodeExecutor.execute {
            try {
                val input = contentResolver.openInputStream(uri)
                    ?: error("Android could not open the selected file.")
                val tempFile = File(cacheDir, "selected-input.dng")
                input.use { source ->
                    tempFile.outputStream().use { destination -> source.copyTo(destination) }
                }
                runOnUiThread { status.text = "Decoding with LibRaw…" }
                val bitmap: Bitmap? = LibRawDecoder.nativeDecodeToBitmap(tempFile.absolutePath)
                runOnUiThread {
                    if (bitmap == null) {
                        status.text = "LibRaw could not decode this file."
                    } else {
                        preview.setImageBitmap(bitmap)
                        status.text = "Decoded ${bitmap.width} × ${bitmap.height} pixels."
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "Could not decode file: ${error.message ?: "unknown error"}"
                }
            }
        }
    }

    override fun onDestroy() {
        decodeExecutor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_OPEN_DNG = 1001
    }
}
