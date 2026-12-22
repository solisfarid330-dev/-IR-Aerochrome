package dev.iraerochrome

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.exifinterface.media.ExifInterface
import dev.iraerochrome.raw.AerochromeProcessor
import dev.iraerochrome.raw.LibRawDecoder
import java.io.File
import java.io.InputStream
import java.text.DecimalFormat
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private lateinit var details: TextView
    private lateinit var exportButton: Button
    private var workingBitmap: Bitmap? = null
    private var sourceBitmap: Bitmap? = null
    private lateinit var whiteBalanceSpinner: Spinner
    private lateinit var temperatureSeek: SeekBar
    private lateinit var tintSeek: SeekBar
    private lateinit var temperatureLabel: TextView
    private lateinit var tintLabel: TextView
    private lateinit var mixerLabels: Array<TextView>
    private lateinit var mixerSeeks: Array<SeekBar>
    private var whiteBalanceEnabled = false
    private var temperature = 5500
    private var tint = 0
    private val channelMix = intArrayOf(100, 0, 0, 0, 100, 0, 0, 0, 100)
    private var updatingControls = false
    private var renderToken = 0
    private var temporaryRawFile: File? = null
    private var selectedName: String = "aerochrome"
    private var loadToken = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cacheDir.listFiles()?.filter { it.name.startsWith("selected-") }?.forEach { it.delete() }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(16))
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "IR-Aerochrome"
            textSize = 26f
        }
        val subtitle = TextView(this).apply {
            text = "Ricoh GXR S10 · DNG, JPEG & PNG"
            textSize = 14f
            setPadding(0, 0, 0, dp(12))
        }
        val importButton = Button(this).apply {
            text = "Open image"
            setOnClickListener { openImagePicker() }
        }
        status = TextView(this).apply {
            text = "Open one DNG, JPEG or PNG image to begin."
            textSize = 14f
            setPadding(0, dp(8), 0, dp(8))
        }
        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Current image"
            visibility = View.GONE
        }
        details = TextView(this).apply {
            textSize = 13f
            setPadding(0, dp(8), 0, dp(8))
        }
        exportButton = Button(this).apply {
            text = "Export JPEG"
            isEnabled = false
            setOnClickListener { createExportDocument() }
        }
        content.addView(title)
        content.addView(subtitle)
        content.addView(importButton)
        content.addView(status)
        content.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        content.addView(sectionTitle("WHITE BALANCE"))
        whiteBalanceSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("As decoded", "Daylight · 5500 K", "Cloudy · 6500 K", "Shade · 7500 K",
                    "Tungsten · 3200 K", "Fluorescent · 4000 K", "Custom"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (updatingControls) return
                    when (position) {
                        0 -> { whiteBalanceEnabled = false; temperature = 5500; tint = 0 }
                        1 -> setWhiteBalance(5500, 0)
                        2 -> setWhiteBalance(6500, 0)
                        3 -> setWhiteBalance(7500, 0)
                        4 -> setWhiteBalance(3200, 0)
                        5 -> setWhiteBalance(4000, 0)
                        6 -> whiteBalanceEnabled = true
                    }
                    syncWhiteBalanceControls()
                    renderLook()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }
        content.addView(whiteBalanceSpinner)
        temperatureLabel = TextView(this).apply { textSize = 13f }
        content.addView(temperatureLabel)
        temperatureSeek = SeekBar(this).apply {
            max = 800
            progress = 350
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    temperature = 2000 + progress * 10
                    temperatureLabel.text = "Temperature: " + temperature + " K"
                    if (fromUser) { whiteBalanceEnabled = true; selectCustomWhiteBalance() }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) { renderLook() }
            })
        }
        content.addView(temperatureSeek)
        tintLabel = TextView(this).apply { textSize = 13f }
        content.addView(tintLabel)
        tintSeek = SeekBar(this).apply {
            max = 200
            progress = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    tint = progress - 100
                    tintLabel.text = "Tint: " + if (tint > 0) "+$tint" else tint.toString()
                    if (fromUser) { whiteBalanceEnabled = true; selectCustomWhiteBalance() }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) { renderLook() }
            })
        }
        content.addView(tintSeek)

        content.addView(sectionTitle("RGB CHANNEL MIXER"))
        content.addView(TextView(this).apply {
            text = "Each output channel mixes the original R, G and B channels. Values are percentages; negative values subtract and values above 100 amplify."
            textSize = 12f
        })
        mixerLabels = Array(9) { TextView(this) }
        mixerSeeks = Array(9) { index ->
            SeekBar(this).apply {
                max = 400
                progress = if (index % 4 == 0) 300 else 200
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        channelMix[index] = progress - 200
                        updateMixerLabel(index)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) { renderLook() }
                })
            }
        }
        val rowNames = listOf("RED OUTPUT", "GREEN OUTPUT", "BLUE OUTPUT")
        for (row in 0..2) {
            content.addView(TextView(this).apply {
                text = rowNames[row]
                textSize = 14f
                setPadding(0, dp(10), 0, 0)
            })
            for (column in 0..2) {
                val index = row * 3 + column
                content.addView(mixerLabels[index].apply { textSize = 12f })
                content.addView(mixerSeeks[index])
            }
        }
        content.addView(Button(this).apply {
            text = "Reset channel mixer"
            setOnClickListener { resetMixer() }
        })
        content.addView(Button(this).apply {
            text = "Reset white balance"
            setOnClickListener {
                updatingControls = true
                whiteBalanceSpinner.setSelection(0)
                updatingControls = false
                whiteBalanceEnabled = false
                temperature = 5500
                tint = 0
                syncWhiteBalanceControls()
                renderLook()
            }
        })
        content.addView(details)
        content.addView(exportButton)
        val scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        setPadding(0, dp(16), 0, dp(4))
    }

    private fun setWhiteBalance(kelvin: Int, tintValue: Int) {
        whiteBalanceEnabled = true
        temperature = kelvin
        tint = tintValue
    }

    private fun syncWhiteBalanceControls() {
        updatingControls = true
        temperatureSeek.progress = ((temperature - 2000) / 10).coerceIn(0, 800)
        tintSeek.progress = (tint + 100).coerceIn(0, 200)
        temperatureLabel.text = "Temperature: " + temperature + " K"
        tintLabel.text = "Tint: " + if (tint > 0) "+$tint" else tint.toString()
        updatingControls = false
    }

    private fun selectCustomWhiteBalance() {
        if (whiteBalanceSpinner.selectedItemPosition != 6) {
            updatingControls = true
            whiteBalanceSpinner.setSelection(6)
            updatingControls = false
        }
    }

    private fun updateMixerLabel(index: Int) {
        val source = listOf("Red input", "Green input", "Blue input")[index % 3]
        val value = channelMix[index]
        mixerLabels[index].text = source + ": " + if (value > 0) "+$value%" else "$value%"
    }

    private fun resetMixer() {
        val defaults = intArrayOf(100, 0, 0, 0, 100, 0, 0, 0, 100)
        for (i in 0..8) {
            channelMix[i] = defaults[i]
            mixerSeeks[i].progress = defaults[i] + 200
            updateMixerLabel(i)
        }
        renderLook()
    }

    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "image/jpeg", "image/png", "image/x-adobe-dng", "image/dng",
                "application/octet-stream"
            ))
            // Deliberately single-select: the editor has one working image at a time.
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
        }
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    private fun createExportDocument() {
        if (workingBitmap == null) return
        val base = selectedName.substringBeforeLast('.', selectedName)
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "aerochrome" }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/jpeg"
            putExtra(Intent.EXTRA_TITLE, "${base}_aerochrome.jpg")
        }
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    @Deprecated("Uses Android document intents for broad compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        when (requestCode) {
            REQUEST_IMPORT -> loadImage(data.data!!)
            REQUEST_EXPORT -> exportJpeg(data.data!!)
        }
    }

    private fun loadImage(uri: Uri) {
        val name = queryDisplayName(uri) ?: "image"
        if (!isSupported(name, uri)) {
            status.text = "Unsupported file. Choose a DNG, JPEG or PNG."
            return
        }
        val token = ++loadToken
        status.text = "Loading $name…"
        exportButton.isEnabled = false

        executor.execute {
            var newTemporary: File? = null
            try {
                val bitmap = if (name.substringAfterLast('.', "").equals("dng", true) ||
                    contentResolver.getType(uri)?.contains("dng", true) == true) {
                    newTemporary = File.createTempFile("selected-", ".dng", cacheDir)
                    contentResolver.openInputStream(uri)?.use { input ->
                        newTemporary!!.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Unable to read the selected DNG.")
                    LibRawDecoder.nativeDecodeToBitmap(newTemporary!!.absolutePath)
                } else {
                    contentResolver.openInputStream(uri)?.use { input ->
                        BitmapFactory.decodeStream(input)
                    }
                } ?: error("This image could not be decoded.")

                val info = readImageInfo(uri, name, bitmap.width, bitmap.height)
                runOnUiThread {
                    if (token != loadToken || isFinishing) {
                        newTemporary?.delete()
                        return@runOnUiThread
                    }
                    temporaryRawFile?.delete()
                    temporaryRawFile = newTemporary
                    val oldSource = sourceBitmap
                    val oldWorking = workingBitmap
                    sourceBitmap = bitmap
                    workingBitmap = bitmap
                    selectedName = name
                    preview.setImageBitmap(bitmap)
                    preview.visibility = View.VISIBLE
                    details.text = info
                    if (oldWorking != null && oldWorking !== oldSource && oldWorking !== bitmap) oldWorking.recycle()
                    if (oldSource != null && oldSource !== oldWorking && oldSource !== bitmap) oldSource.recycle()
                    status.text = "Image ready. Adjust white balance and the RGB channel mixer."
                    exportButton.isEnabled = true
                    renderLook()
                }
            } catch (e: Exception) {
                newTemporary?.delete()
                runOnUiThread {
                    if (token == loadToken) {
                        status.text = "Could not open image: ${e.message ?: "decode error"}"
                        exportButton.isEnabled = workingBitmap != null
                    }
                }
            }
        }
    }


    /** Re-render every adjustment from the untouched decoded source. */
    private fun renderLook() {
        val source = sourceBitmap ?: return
        val token = ++renderToken
        val temp = temperature
        val tintValue = tint
        val mix = channelMix.copyOf()
        val useWhiteBalance = whiteBalanceEnabled
        status.text = "Rendering preview…"
        executor.execute {
            var rendered: Bitmap? = null
            try {
                val input = IntArray(source.width * source.height)
                source.getPixels(input, 0, source.width, 0, 0, source.width, source.height)
                val output = AerochromeProcessor.apply(input, temp, tintValue, mix, useWhiteBalance)
                rendered = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                rendered!!.setPixels(output, 0, source.width, 0, 0, source.width, source.height)
                runOnUiThread {
                    if (token != renderToken || isFinishing) {
                        rendered?.recycle()
                        return@runOnUiThread
                    }
                    val previous = workingBitmap
                    workingBitmap = rendered
                    preview.setImageBitmap(rendered)
                    if (previous != null && previous !== source && previous !== rendered && !previous.isRecycled) previous.recycle()
                    status.text = "Preview ready · WB " +
                        (if (useWhiteBalance) temp.toString() + " K / tint " + tintValue else "as decoded") +
                        " · custom RGB mix."
                    exportButton.isEnabled = true
                }
            } catch (e: Exception) {
                rendered?.recycle()
                runOnUiThread {
                    if (token == renderToken) status.text = "Rendering failed: " + (e.message ?: "processing error")
                }
            }
        }
    }

    private fun exportJpeg(uri: Uri) {
        val bitmap = workingBitmap ?: return
        status.text = "Exporting JPEG…"
        executor.execute {
            try {
                contentResolver.openOutputStream(uri, "w")?.use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
                        error("JPEG encoding failed.")
                    }
                    output.flush()
                } ?: error("Unable to create the selected output file.")
                runOnUiThread { status.text = "JPEG exported. The app has not retained an output copy." }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Export failed: ${e.message ?: "write error"}" }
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

    private fun readImageInfo(uri: Uri, name: String, width: Int, height: Int): String {
        var camera = "Not recorded"
        var captured = "Not recorded"
        try {
            contentResolver.openInputStream(uri)?.use { input: InputStream ->
                val exif = ExifInterface(input)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                camera = listOfNotNull(
                    make?.takeIf { it.isNotBlank() },
                    model?.takeIf { it.isNotBlank() }
                ).joinToString(" ").ifBlank { "Not recorded" }
                captured = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                    ?: "Not recorded"
            }
        } catch (_: Exception) { }

        val size = try {
            contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1L
            } ?: -1L
        } catch (_: Exception) { -1L }
        val sizeText = if (size >= 0) {
            if (size >= 1048576L) "${DecimalFormat("0.00").format(size / 1048576.0)} MB"
            else "${DecimalFormat("0.0").format(size / 1024.0)} KB"
        } else "Unavailable"

        return "File: $name\nDimensions: $width × $height\nSize: $sizeText\nCaptured: $captured\nCamera: $camera"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        loadToken++
        renderToken++
        executor.shutdownNow()
        temporaryRawFile?.delete()
        cacheDir.listFiles()?.filter { it.name.startsWith("selected-") }?.forEach { it.delete() }
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_IMPORT = 1001
        private const val REQUEST_EXPORT = 1002
    }
}
