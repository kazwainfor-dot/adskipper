package com.example.adskipper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class AdSkipperService : AccessibilityService() {

    companion object {
        var instance: AdSkipperService? = null
        const val THRESH = 0.85
    }

    private val baseLabels = setOf(
        "x", "×", "✕", "✖", "close", "close ad", "skip", "skip ad", "skip ads",
        "dismiss", "no thanks", "lewati", "lewati iklan", "tutup", "tutup iklan"
    )
    private val idHints = listOf("close", "skip", "dismiss")

    private var lastClick = 0L
    private var lastPkg = ""
    private var lastToast = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var cvReady = false
    @Volatile private var scanning = false

    private val scanner = object : Runnable {
        override fun run() {
            scanScreen()
            handler.postDelayed(this, 1500)
        }
    }

    private fun prefs() = getSharedPreferences("cfg", MODE_PRIVATE)

    private fun targets() = prefs().getString("pkgs", "").orEmpty()
        .split(",").map { it.trim() }.filter { it.isNotEmpty() }

    private fun labels(): Set<String> = baseLabels + prefs().getString("kw", "").orEmpty()
        .split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    private fun templateFiles(): List<File> =
        File(filesDir, "templates").listFiles()?.filter { it.extension == "png" }.orEmpty()

    private fun say(msg: String, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastToast < 3000) return
        lastToast = now
        handler.post { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun currentPkg(): String =
        rootInActiveWindow?.packageName?.toString() ?: lastPkg

    override fun onServiceConnected() {
        instance = this
        cvReady = try { OpenCVLoader.initLocal() } catch (e: Throwable) { false }
        say(if (cvReady) "Ad Skipper aktif (OpenCV OK)" else "Ad Skipper aktif, OpenCV GAGAL dimuat", true)
        handler.post(scanner)
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            pkg != "com.android.systemui"
        ) lastPkg = pkg

        val t = targets()
        if (t.isEmpty() || pkg !in t) return

        val now = System.currentTimeMillis()
        if (now - lastClick < 800) return

        val root = rootInActiveWindow ?: return
        val node = findCloseNode(root, labels()) ?: return
        if (click(node)) lastClick = now
    }

    private fun findCloseNode(node: AccessibilityNodeInfo?, labels: Set<String>): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null

        val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        val id = node.viewIdResourceName?.lowercase().orEmpty()

        val labelMatch = (text.isNotEmpty() && text.length <= 20 &&
                (text in labels || text.startsWith("skip") || text.startsWith("lewati"))) ||
                (desc.isNotEmpty() && desc.length <= 20 &&
                        (desc in labels || desc.startsWith("skip") || desc.startsWith("lewati")))
        val idMatch = id.isNotEmpty() && idHints.any { id.substringAfterLast('/').contains(it) }

        if (labelMatch || idMatch) return node

        for (i in 0 until node.childCount) {
            findCloseNode(node.getChild(i), labels)?.let { return it }
        }
        return null
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            n = n.parent
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.isEmpty) return false
        return tap(r.exactCenterX(), r.exactCenterY())
    }

    private fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    // ---------- Deteksi gambar ----------

    private fun scanScreen() {
        if (Build.VERSION.SDK_INT < 30 || scanning) return
        val pkg = currentPkg()
        if (pkg.isEmpty() || pkg == packageName) return

        val t = targets()
        if (t.isEmpty()) { say("Package name belum diisi/disimpan"); return }
        if (pkg !in t) {
            if (pkg != "com.android.systemui" && !pkg.contains("launcher"))
                say("Terdeteksi: $pkg (tidak ada di daftar)")
            return
        }
        if (!cvReady) { say("OpenCV gagal dimuat"); return }
        val files = templateFiles()
        if (files.isEmpty()) { say("Belum ada tombol tersimpan"); return }
        if (System.currentTimeMillis() - lastClick < 2500) return

        scanning = true
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                try {
                    val hb = result.hardwareBuffer
                    val hw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                    val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                    hb.close()
                    if (bmp != null) matchAndTap(bmp, files, pkg)
                } catch (e: Throwable) {
                    say("Error: ${e.javaClass.simpleName}")
                } finally {
                    scanning = false
                }
            }

            override fun onFailure(errorCode: Int) {
                scanning = false
                say("Screenshot gagal, kode $errorCode")
            }
        })
    }

    private fun matchAndTap(bmp: Bitmap, files: List<File>, pkg: String) {
        val rgba = Mat()
        Utils.bitmapToMat(bmp, rgba)
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        var best = 0.0
        var clicked = false
        for (f in files) {
            val tpl = Imgcodecs.imread(f.absolutePath, Imgcodecs.IMREAD_GRAYSCALE)
            if (tpl.empty() || tpl.cols() > gray.cols() || tpl.rows() > gray.rows()) {
                tpl.release()
                continue
            }
            val res = Mat()
            Imgproc.matchTemplate(gray, tpl, res, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(res)
            val w = tpl.cols()
            val h = tpl.rows()
            tpl.release()
            res.release()
            if (mm.maxVal > best) best = mm.maxVal
            if (mm.maxVal >= THRESH) {
                val cx = (mm.maxLoc.x + w / 2.0).toFloat()
                val cy = (mm.maxLoc.y + h / 2.0).toFloat()
                lastClick = System.currentTimeMillis()
                handler.post { tap(cx, cy) }
                say("Klik tombol, skor %.2f".format(mm.maxVal), true)
                clicked = true
                break
            }
        }
        if (!clicked) say("Game OK | tombol: ${files.size} | skor terbaik: %.2f".format(best))
        rgba.release()
        gray.release()
    }

    fun scheduleShot(delayMs: Long) {
        if (Build.VERSION.SDK_INT < 30) {
            Toast.makeText(this, "Butuh Android 11 ke atas", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Pindah ke game, munculkan iklan. Screenshot dalam ${delayMs / 1000} detik", Toast.LENGTH_LONG).show()
        handler.postDelayed({ captureShot() }, delayMs)
    }

    private fun captureShot() {
        if (Build.VERSION.SDK_INT < 30) return
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                try {
                    val hb = result.hardwareBuffer
                    val hw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                    val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                    hb.close()
                    if (bmp != null) {
                        FileOutputStream(File(filesDir, "shot.png")).use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        handler.post {
                            Toast.makeText(this@AdSkipperService,
                                "Screenshot tersimpan. Buka Ad Skipper lalu pilih tombol X",
                                Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Throwable) {
                }
            }

            override fun onFailure(errorCode: Int) {
                handler.post {
                    Toast.makeText(this@AdSkipperService, "Screenshot gagal (kode $errorCode)", Toast.LENGTH_LONG).show()
                }
            }
        })
    }

    override fun onInterrupt() {}
}
