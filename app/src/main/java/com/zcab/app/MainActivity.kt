package com.zcab.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val gold = Color.rgb(212, 175, 55)
    private val background = Color.rgb(13, 13, 15)
    private val panel = Color.rgb(29, 29, 33)
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = background
        window.navigationBarColor = background

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(24))
            setBackgroundColor(this@MainActivity.background)
        }
        val scroll = ScrollView(this).apply { addView(page) }

        page.addView(label("Z-CAB", 34f, gold, true))
        page.addView(label("DUTY MANAGEMENT", 12f, Color.LTGRAY, true))
        page.addView(space(26))
        page.addView(label("Welcome", 25f, Color.WHITE, true))
        page.addView(label("Your school and college transport companion.", 14f, Color.LTGRAY))
        page.addView(space(22))

        val statusCard = card()
        statusCard.addView(label("TODAY'S DUTY", 12f, gold, true))
        status = label("No duty started", 19f, Color.WHITE, true)
        statusCard.addView(status)
        statusCard.addView(label("Duty updates will appear here.", 13f, Color.LTGRAY))
        page.addView(statusCard)

        page.addView(space(22))
        page.addView(label("Choose your workspace", 18f, Color.WHITE, true))
        page.addView(space(10))
        addRole(page, "Admin", "Manage routes, drivers and duty schedules")
        addRole(page, "Parent", "View child journey updates")
        addRole(page, "Driver", "View assigned trips and duty checkpoints")

        page.addView(space(18))
        val start = Button(this).apply {
            text = "START DUTY"
            setTextColor(Color.BLACK)
            setBackgroundColor(gold)
            textSize = 14f
            setOnClickListener {
                val time = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                status.text = "Duty started • $time"
                Toast.makeText(this@MainActivity, "Duty started", Toast.LENGTH_SHORT).show()
            }
        }
        page.addView(start, LinearLayout.LayoutParams(-1, dp(52)))
        page.addView(space(10))
        page.addView(label("Basic starter build • Firebase and live tracking are not connected yet.", 11f, Color.GRAY))
        setContentView(scroll)
    }

    private fun addRole(parent: LinearLayout, title: String, subtitle: String) {
        val box = card()
        box.addView(label(title, 18f, gold, true))
        box.addView(label(subtitle, 13f, Color.LTGRAY))
        box.setOnClickListener {
            Toast.makeText(this, "$title workspace selected. Sign-in will be added later.", Toast.LENGTH_LONG).show()
        }
        parent.addView(box)
        parent.addView(space(10))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setBackgroundColor(panel)
        elevation = dp(2).toFloat()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
