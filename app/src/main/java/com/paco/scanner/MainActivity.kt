package com.paco.scanner

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File

class MainActivity : ComponentActivity() {
    private val pages = mutableListOf<File>()
    private lateinit var status: TextView
    private lateinit var count: TextView
    private lateinit var thumbs: LinearLayout
    private lateinit var thumbsScroller: HorizontalScrollView
    private lateinit var p: Style.Palette
    private val thumbCache = HashMap<String, Bitmap?>()
    private var pendingPhoto: File? = null

    /** Google's on-phone document scanner: finds edges, straightens, cleans up, multi-page. */
    private val autoScan = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val scan = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            var added = 0
            scan?.pages?.forEach { page -> if (addFromUri(page.imageUri, "autoscan")) added++ }
            updateStatus()
            if (added > 0) toast("Added $added page(s)")
        }
    }

    private val review = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.getStringExtra("accepted_path")?.let { pages.add(File(it)) }
            pendingPhoto = null
            updateStatus()
        } else {
            pendingPhoto = null
            updateStatus()
            // Retake: open the camera again straight away (Back just returns here).
            if (result.resultCode == ScanReviewActivity.RESULT_RETAKE) launchCamera()
        }
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val photo = pendingPhoto
        if (ok && photo != null && ImageFiles.normalize(photo)) {
            review.launch(Intent(this, ScanReviewActivity::class.java).putExtra("path", photo.absolutePath))
        } else {
            pendingPhoto = null
            updateStatus()
        }
    }

    private val pickImages = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        var added = 0
        uris.forEach { if (addFromUri(it, "import")) added++ }
        updateStatus()
        if (uris.isNotEmpty() && added < uris.size) toast("${uris.size - added} picture(s) couldn't be read")
    }

    private val straighten = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val path = result.data?.getStringExtra("corrected_path")
            if (path != null && pages.isNotEmpty()) pages[pages.lastIndex] = File(path)
            updateStatus()
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun dp(n: Number) = Style.dp(this, n)

    /** Shows how many pages are waiting, with a small picture of each (tap one to check or trash it). */
    private fun updateStatus() {
        count.text = pages.size.toString()
        status.text = when (pages.size) {
            1 -> "page ready"
            else -> "pages ready"
        }
        thumbs.removeAllViews()
        pages.forEachIndexed { i, file ->
            val bmp = thumbCache.getOrPut(file.absolutePath) { ImageFiles.decodeForPdf(file, 240) }
            val frame = FrameLayout(this).apply {
                background = Style.rounded(this@MainActivity, Color.WHITE, 10, p.border)
                clipToOutline = true
                isClickable = true
                contentDescription = "Page ${i + 1}"
                setOnClickListener { showPage(i) }
            }
            if (bmp != null) frame.addView(ImageView(this).apply { setImageBitmap(bmp); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, -1))
            frame.addView(Style.text(this, "${i + 1}", 11f, Color.WHITE, Style.medium).apply {
                gravity = Gravity.CENTER
                background = Style.oval(this@MainActivity, Style.withAlpha(Color.BLACK, 140))
            }, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(4), dp(4)) })
            thumbs.addView(frame, LinearLayout.LayoutParams(dp(62), dp(82)).apply { rightMargin = dp(8) })
        }
        thumbsScroller.visibility = if (pages.isEmpty()) View.GONE else View.VISIBLE
    }

    /** Copies an image into app storage, makes it upright, and adds it as a page. */
    private fun addFromUri(uri: Uri, prefix: String): Boolean {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        val dest = File(dir, "${prefix}_${System.nanoTime()}.jpg")
        return try {
            contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
            if (dest.length() > 0 && ImageFiles.normalize(dest)) { pages.add(dest); true } else { dest.delete(); false }
        } catch (e: Exception) {
            dest.delete(); false
        }
    }

    private fun launchAutoScan() {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(50)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(this)
            .addOnSuccessListener { sender -> autoScan.launch(IntentSenderRequest.Builder(sender).build()) }
            .addOnFailureListener { e ->
                toast("Google's scanner isn't ready on this phone (${e.message}). Use Take a picture instead.")
            }
    }

    private fun launchCamera() {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        val photo = File(dir, "page_${System.nanoTime()}.jpg")
        pendingPhoto = photo
        takePhoto.launch(FileProvider.getUriForFile(this, "$packageName.fileprovider", photo))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(Style.themeRes(this))
        super.onCreate(savedInstanceState)
        // Android may close this screen while the camera is open; bring the pages back.
        savedInstanceState?.getStringArrayList("pages")?.map(::File)?.filter { it.exists() }?.let(pages::addAll)
        pendingPhoto = savedInstanceState?.getString("pendingPhoto")?.let(::File)

        p = Style.palette(this)
        Style.setUpWindow(this, p)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(28)) }

        // Header: back, title, short description.
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, 0) }
        header.addView(Style.iconBadge(this, R.drawable.ic_back, p.text, Style.touchable(Style.oval(this, p.surface, p.border, 1), Style.withAlpha(p.accent, 50)), 44, 22).apply {
            isClickable = true; contentDescription = "Back"; setOnClickListener { finish() }
        })
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0)
            addView(Style.text(this@MainActivity, "New document", 24f, p.text, Style.display))
            addView(Style.text(this@MainActivity, "Add pages, check them, save one PDF", 13f, p.muted).apply { setPadding(0, dp(2), 0, 0) })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        layout.addView(header)

        // Pages card: big count and a strip of page pictures.
        val pagesCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = Style.rounded(this@MainActivity, p.surface, 22, p.border)
        }
        val countRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        count = Style.text(this, "0", 38f, p.accent, Style.display)
        countRow.addView(count)
        status = Style.text(this, "", 16f, p.text, Style.medium).apply { setPadding(dp(12), 0, 0, 0) }
        countRow.addView(status, LinearLayout.LayoutParams(0, -2, 1f))
        pagesCard.addView(countRow)
        thumbs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        thumbsScroller = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; setPadding(0, dp(12), 0, 0); clipToPadding = false; addView(thumbs) }
        pagesCard.addView(thumbsScroller)
        layout.addView(pagesCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22); bottomMargin = dp(16) })

        // Main action.
        layout.addView(Style.button(this, p, "Scan with auto edges", R.drawable.ic_scan, Style.Kind.FILLED, 56, 16f) { launchAutoScan() }, LinearLayout.LayoutParams(-1, -2))

        // Other ways to add or fix pages, two to a row.
        fun tile(label: String, icon: Int, action: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(12), dp(14))
            minimumHeight = dp(96)
            background = Style.touchable(Style.rounded(this@MainActivity, p.surface, 18, p.border), Style.withAlpha(p.accent, 40))
            isClickable = true
            contentDescription = label
            setOnClickListener { action() }
            addView(Style.iconBadge(this@MainActivity, icon, p.accent, Style.oval(this@MainActivity, Style.withAlpha(p.accent, if (p.dark) 34 else 26)), 38, 20))
            addView(Style.text(this@MainActivity, label, 14f, p.text, Style.medium).apply { setPadding(0, dp(10), 0, 0) })
        }
        fun tileRow(a: LinearLayout, b: LinearLayout) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(a, LinearLayout.LayoutParams(0, -1, 1f).apply { rightMargin = dp(10) })
            row.addView(b, LinearLayout.LayoutParams(0, -1, 1f))
            layout.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
        tileRow(tile("Take a picture", R.drawable.ic_camera) { launchCamera() },
            tile("Import pictures", R.drawable.ic_photo) { pickImages.launch("image/*") })
        tileRow(tile("Straighten last page", R.drawable.ic_straighten) {
            if (pages.isEmpty()) toast("Add a page first")
            else straighten.launch(Intent(this, CropActivity::class.java).putExtra("path", pages.last().absolutePath))
        }, tile("Review or trash pages", R.drawable.ic_pages) { reviewPages() })

        // Finish.
        layout.addView(Style.button(this, p, "Save pages as PDF", R.drawable.ic_save, Style.Kind.INVERSE, 56, 16f) {
            if (pages.isEmpty()) toast("Add a page first")
            else Documents.pickFolder(this) { folder ->
                Documents.askName(this, "Name this document", Documents.defaultName(), "Save") { savePdf(folder, it) }
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        layout.addView(Style.button(this, p, "Clear current pages", R.drawable.ic_clear, Style.Kind.OUTLINED, 48, 14f) {
            pages.clear(); updateStatus()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        layout.addView(Style.text(this,
            "Scan with auto edges finds the page edges, straightens and cleans up each page for you. " +
                "Take a picture stops at a review screen where you can adjust corners by hand.", 12.5f, p.muted).apply {
            setPadding(dp(4), dp(18), dp(4), 0); setLineSpacing(0f, 1.15f)
        })
        updateStatus()
        val scroller = ScrollView(this).apply { addView(layout) }
        val frame = FrameLayout(this).apply { setBackgroundColor(p.bg); addView(scroller) }
        Style.padForSystemBars(frame)
        setContentView(frame)

        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_START_SCAN, false)) launchAutoScan()
    }

    /** Lists the pages waiting to be saved; tap one to see it and trash it if it's a bad picture. */
    private fun reviewPages() {
        if (pages.isEmpty()) { toast("No pages yet"); return }
        android.app.AlertDialog.Builder(this)
            .setTitle("Pages ready (${pages.size})")
            .setItems(Array(pages.size) { "Page ${it + 1}" }) { _, i -> showPage(i) }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showPage(index: Int) {
        val file = pages.getOrNull(index) ?: return
        val preview = ImageView(this).apply {
            adjustViewBounds = true
            setImageBitmap(ImageFiles.decodeForPdf(file, 1200))
            setPadding(24, 24, 24, 0)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Page ${index + 1}")
            .setView(preview)
            .setPositiveButton("Keep", null)
            .setNegativeButton("Trash this page") { _, _ ->
                pages.removeAt(index)
                file.delete()
                updateStatus()
                toast("Page ${index + 1} trashed")
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("pages", ArrayList(pages.map { it.absolutePath }))
        pendingPhoto?.let { outState.putString("pendingPhoto", it.absolutePath) }
    }

    private fun savePdf(folder: String, name: String) {
        if (pages.isEmpty()) { toast("Add a page first"); return }
        val segments = Documents.cleanFolder(folder).ifEmpty { listOf(Documents.DEFAULT_FOLDER) }
        val dir = segments.fold(Documents.docsRoot(this)) { parent, s -> File(parent, s) }.apply { mkdirs() }
        val file = Documents.uniqueFile(dir, name)
        val pdf = PdfDocument()
        var count = 0
        try {
            pages.forEach { img ->
                val bitmap = ImageFiles.decodeForPdf(img) ?: return@forEach
                // US Letter, turned sideways for wide pages.
                val landscape = bitmap.width > bitmap.height
                val pw = if (landscape) 792 else 612
                val ph = if (landscape) 612 else 792
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, count + 1).create())
                val scale = minOf((pw - 36f) / bitmap.width, (ph - 36f) / bitmap.height)
                val w = bitmap.width * scale
                val h = bitmap.height * scale
                page.canvas.drawBitmap(bitmap, null, RectF((pw - w) / 2, (ph - h) / 2, (pw + w) / 2, (ph + h) / 2), null)
                pdf.finishPage(page)
                bitmap.recycle()
                count++
            }
            if (count == 0) { toast("No readable images"); return }
            file.outputStream().use { pdf.writeTo(it) }
        } catch (e: Exception) {
            toast("PDF failed: ${e.message}"); return
        } finally {
            pdf.close()
        }
        pages.clear()
        val savedIn = Documents.saveToPhone(this, file, segments)
        updateStatus()
        status.text = "Saved ${file.nameWithoutExtension}"
        val message = if (savedIn != null) "Saved to your phone in $savedIn.\n\nYou can find it in My Files under Documents, or on the home screen here."
            else "Saved in the app, but it couldn't be copied to your phone's Documents folder. You can still open or share it from the home screen."
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        box.addView(TextView(this).apply { text = message; textSize = 16f })
        val upload = TextView(this).apply { textSize = 17f; minHeight = pad * 3; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, pad / 2, 0, pad / 2) }
        box.addView(upload)
        fun startUpload() {
            upload.text = "Uploading to ${SiteUpload.siteName(this)}…"
            upload.setOnClickListener(null)
            SiteUpload.upload(this, file, segments) { result ->
                if (result.busy) return@upload
                upload.text = if (result.ok) "✓ ${result.message}" else "${result.message}\n\nTap here to try again."
                if (!result.ok) upload.setOnClickListener { startUpload() }
            }
        }
        if (SiteUpload.autoUpload(this)) startUpload()
        else {
            upload.text = "Upload to my site"
            upload.setTextColor(p.accent)
            upload.setOnClickListener {
                if (SiteUpload.isSetUp(this)) startUpload()
                else SiteUpload.showPairPrompt(this) { if (SiteUpload.isSetUp(this)) startUpload() }
            }
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("PDF saved")
            .setView(box)
            .setPositiveButton("Done", null)
            .setNeutralButton("Share") { _, _ -> Documents.share(this, file) }
            .setNegativeButton("Open") { _, _ -> Documents.open(this, file) }
            .show()
    }

    companion object {
        const val EXTRA_START_SCAN = "start_scan"
    }
}
