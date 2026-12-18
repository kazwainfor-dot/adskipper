package com.example.adskipper

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class SelectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shot = File(filesDir, "shot.png")
        val bmp = if (shot.exists()) BitmapFactory.decodeFile(shot.path) else null
        if (bmp == null) {
            Toast.makeText(this, "Belum ada screenshot. Ambil dulu dari menu utama.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val view = RegionView(this, bmp)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(Button(this).apply {
            text = "Simpan tombol terpilih"
            setOnClickListener {
                val r = view.selection()
                if (r == null || r.width() < 8 || r.height() < 8) {
                    Toast.makeText(this@SelectActivity,
                        "Seret jari untuk membingkai tombol X dulu", Toast.LENGTH_SHORT).show()
                } else {
                    val crop = Bitmap.createBitmap(bmp, r.left, r.top, r.width(), r.height())
                    val dir = File(filesDir, "templates")
                    dir.mkdirs()
                    FileOutputStream(File(dir, "t_${System.currentTimeMillis()}.png")).use {
                        crop.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    Toast.makeText(this@SelectActivity, "Tombol tersimpan", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        })
        setContentView(root)
    }
}

class RegionView(ctx: Context, private val bmp: Bitmap) : View(ctx) {
    private val paint = Paint().apply {
        style = Paint.Style.STROKE
        color = Color.RED
        strokeWidth = 5f
    }
    private var sx = 0f
    private var sy = 0f
    private var ex = 0f
    private var ey = 0f
    private var has = false

    private fun scale() = minOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
    private fun offX() = (width - bmp.width * scale()) / 2f
    private fun offY() = (height - bmp.height * scale()) / 2f

    override fun onDraw(c: Canvas) {
        val m = Matrix()
        m.setScale(scale(), scale())
        m.postTranslate(offX(), offY())
        c.drawBitmap(bmp, m, null)
        if (has) c.drawRect(minOf(sx, ex), minOf(sy, ey), maxOf(sx, ex), maxOf(sy, ey), paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { sx = e.x; sy = e.y; ex = e.x; ey = e.y; has = true }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> { ex = e.x; ey = e.y }
        }
        invalidate()
        return true
    }

    fun selection(): Rect? {
        if (!has) return null
        val s = scale()
        fun toBx(x: Float) = ((x - offX()) / s).toInt().coerceIn(0, bmp.width)
        fun toBy(y: Float) = ((y - offY()) / s).toInt().coerceIn(0, bmp.height)
        return Rect(
            minOf(toBx(sx), toBx(ex)), minOf(toBy(sy), toBy(ey)),
            maxOf(toBx(sx), toBx(ex)), maxOf(toBy(sy), toBy(ey))
        )
    }
}
