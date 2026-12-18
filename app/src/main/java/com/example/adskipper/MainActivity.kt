package com.example.adskipper

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun label(t: String) = TextView(this).apply { text = t }

        layout.addView(label("1. Package name game (pisahkan dengan koma), contoh:\ncom.supercell.clashofclans\nBisa dilihat di URL Play Store game (id=...)."))
        val pkgs = EditText(this).apply {
            setText(prefs.getString("pkgs", ""))
            hint = "com.nama.game"
        }
        layout.addView(pkgs)

        layout.addView(label("\nKata tombol tambahan (opsional, pisahkan koma), contoh: tutup iklan,selesai"))
        val kw = EditText(this).apply {
            setText(prefs.getString("kw", ""))
            hint = "kata1,kata2"
        }
        layout.addView(kw)

        layout.addView(Button(this).apply {
            text = "Simpan"
            setOnClickListener {
                prefs.edit()
                    .putString("pkgs", pkgs.text.toString())
                    .putString("kw", kw.text.toString())
                    .apply()
                Toast.makeText(context, "Tersimpan", Toast.LENGTH_SHORT).show()
            }
        })

        layout.addView(label("\n2. Aktifkan layanan Ad Skipper di pengaturan Aksesibilitas."))
        layout.addView(Button(this).apply {
            text = "Buka Pengaturan Aksesibilitas"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        layout.addView(label("\n3. Deteksi gambar (untuk iklan yang tombolnya tidak terbaca). Tekan tombol pertama, pindah ke game, dan munculkan iklan dengan tombol X terlihat dalam 10 detik."))
        layout.addView(Button(this).apply {
            text = "Ambil screenshot iklan (10 detik)"
            setOnClickListener {
                val s = AdSkipperService.instance
                if (s == null) {
                    Toast.makeText(context, "Aktifkan layanan Ad Skipper dulu", Toast.LENGTH_LONG).show()
                } else {
                    s.scheduleShot(10000)
                }
            }
        })
        layout.addView(Button(this).apply {
            text = "Pilih tombol X dari screenshot"
            setOnClickListener { startActivity(Intent(this@MainActivity, SelectActivity::class.java)) }
        })
        layout.addView(Button(this).apply {
            text = "Hapus semua tombol tersimpan"
            setOnClickListener {
                File(filesDir, "templates").deleteRecursively()
                Toast.makeText(context, "Terhapus", Toast.LENGTH_SHORT).show()
            }
        })

        setContentView(ScrollView(this).apply { addView(layout) })
    }
}
