package com.example.adskipper

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        layout.addView(TextView(this).apply {
            text = "1. Isi package name game (pisahkan dengan koma), contoh:\ncom.supercell.clashofclans\n\n" +
                    "Package name bisa dilihat di URL Play Store game (id=...)."
        })
        val input = EditText(this).apply {
            setText(prefs.getString("pkgs", ""))
            hint = "com.nama.game"
        }
        layout.addView(input)
        layout.addView(Button(this).apply {
            text = "Simpan"
            setOnClickListener {
                prefs.edit().putString("pkgs", input.text.toString()).apply()
                Toast.makeText(context, "Tersimpan", Toast.LENGTH_SHORT).show()
            }
        })
        layout.addView(TextView(this).apply {
            text = "\n2. Aktifkan layanan Ad Skipper di pengaturan Aksesibilitas."
        })
        layout.addView(Button(this).apply {
            text = "Buka Pengaturan Aksesibilitas"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        setContentView(layout)
    }
}
