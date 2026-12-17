package com.ishansandeep.zeropinger

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var isPinging = false
    private var totalPings = 0
    private var totalLatencyMs = 0L

    private val targets = listOf(
        "Hutch" to "https://clients3.google.com/generate_204",
        "Cloudflare DNS" to "https://1.1.1.1/cdn-cgi/trace",
        "Google DNS" to "https://connectivitycheck.gstatic.com/generate_204"
    )
    private var targetIndex = 0

    private val intervals = listOf(
        "Every 2s" to 2000L,
        "Every 5s" to 5000L,
        "Every 10s" to 10000L
    )
    private var intervalIndex = 1

    private lateinit var tvStatusPill: TextView
    private lateinit var btnPowerContainer: FrameLayout
    private lateinit var tvPowerIcon: TextView
    private lateinit var tvTargetNetwork: TextView
    private lateinit var tvPingInterval: TextView
    private lateinit var tvLogOutput: TextView
    private lateinit var scrollLog: ScrollView

    private val pingRunnable = object : Runnable {
        override fun run() {
            if (!isPinging) return
            runSinglePing()
            handler.postDelayed(this, intervals[intervalIndex].second)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatusPill = findViewById(R.id.tvStatusPill)
        btnPowerContainer = findViewById(R.id.btnPowerContainer)
        tvPowerIcon = findViewById(R.id.tvPowerIcon)
        tvTargetNetwork = findViewById(R.id.tvTargetNetwork)
        tvPingInterval = findViewById(R.id.tvPingInterval)
        tvLogOutput = findViewById(R.id.tvLogOutput)
        scrollLog = findViewById(R.id.scrollLog)

        updateSelectorsUI()
        updateActiveUI(false)

        btnPowerContainer.setOnClickListener {
            if (isPinging) stopPinging() else startPinging()
        }

        findViewById<LinearLayout>(R.id.rowTargetNetwork).setOnClickListener {
            val names = targets.map { it.first }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Select Target Network")
                .setItems(names) { _, which ->
                    targetIndex = which
                    updateSelectorsUI()
                    appendLog("Target switched to ${targets[targetIndex].first}")
                }
                .show()
        }

        findViewById<LinearLayout>(R.id.rowPingInterval).setOnClickListener {
            val labels = intervals.map { it.first }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Select Ping Interval")
                .setItems(labels) { _, which ->
                    intervalIndex = which
                    updateSelectorsUI()
                    appendLog("Interval set to ${intervals[intervalIndex].first}")
                }
                .show()
        }

        findViewById<TextView>(R.id.btnClearLog).setOnClickListener {
            tvLogOutput.text = ""
            totalPings = 0
            totalLatencyMs = 0L
        }

        findViewById<TextView>(R.id.navPinger).setOnClickListener {
            highlightNav(0)
        }

        findViewById<TextView>(R.id.navInfo).setOnClickListener {
            highlightNav(1)
            val netType = getCurrentNetworkType()
            AlertDialog.Builder(this)
                .setTitle("Zero Pinger Info")
                .setMessage("App: Zero Pinger v1.0\nActive Link: $netType\nTarget: ${targets[targetIndex].first}\nInterval: ${intervals[intervalIndex].first}")
                .setPositiveButton("OK", null)
                .show()
        }

        findViewById<TextView>(R.id.navData).setOnClickListener {
            highlightNav(2)
            val avg = if (totalPings > 0) totalLatencyMs / totalPings else 0L
            AlertDialog.Builder(this)
                .setTitle("Session Stats")
                .setMessage("Total Pings: $totalPings\nAverage RTT: ${avg} ms")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun startPinging() {
        isPinging = true
        updateActiveUI(true)
        appendLog("Started pinging ${targets[targetIndex].first} (${intervals[intervalIndex].first})")
        handler.removeCallbacks(pingRunnable)
        handler.post(pingRunnable)
    }

    private fun stopPinging() {
        isPinging = false
        handler.removeCallbacks(pingRunnable)
        updateActiveUI(false)
        appendLog("Pinging stopped.")
    }

    private fun runSinglePing() {
        val targetUrl = targets[targetIndex].second
        executor.execute {
            val start = System.currentTimeMillis()
            var ok = false
            try {
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("Connection", "close")
                }
                conn.connect()
                val code = conn.responseCode
                ok = code in 200..299 || code == 204
                conn.disconnect()
            } catch (_: Exception) {
                ok = false
            }
            val elapsed = System.currentTimeMillis() - start

            handler.post {
                if (!isPinging) return@post
                if (ok) {
                    totalPings++
                    totalLatencyMs += elapsed
                    appendLog("Ping OK          ${elapsed} ms")
                } else {
                    appendLog("Ping Timeout     ${elapsed} ms")
                }
            }
        }
    }

    private fun updateActiveUI(active: Boolean) {
        if (active) {
            tvStatusPill.text = "● Pinging Active"
            tvStatusPill.setBackgroundResource(R.drawable.bg_status_pill_on)
            tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.red_primary))
            btnPowerContainer.setBackgroundResource(R.drawable.bg_power_ring_on)
            tvPowerIcon.setTextColor(ContextCompat.getColor(this, R.color.text_white))
        } else {
            tvStatusPill.text = "● Pinging Standby"
            tvStatusPill.setBackgroundResource(R.drawable.bg_status_pill_off)
            tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
            btnPowerContainer.setBackgroundResource(R.drawable.bg_power_ring_off)
            tvPowerIcon.setTextColor(ContextCompat.getColor(this, R.color.red_primary))
        }
    }

    private fun updateSelectorsUI() {
        tvTargetNetwork.text = "● ${targets[targetIndex].first}  ⌄"
        tvPingInterval.text = "${intervals[intervalIndex].first}  ⌄"
    }

    private fun highlightNav(selected: Int) {
        val activeColor = ContextCompat.getColor(this, R.color.red_primary)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_muted)
        findViewById<TextView>(R.id.navPinger).setTextColor(if (selected == 0) activeColor else inactiveColor)
        findViewById<TextView>(R.id.navInfo).setTextColor(if (selected == 1) activeColor else inactiveColor)
        findViewById<TextView>(R.id.navData).setTextColor(if (selected == 2) activeColor else inactiveColor)
    }

    private fun getCurrentNetworkType(): String {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = cm.activeNetwork ?: return "Disconnected"
        val caps = cm.getNetworkCapabilities(activeNet) ?: return "Connected"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data (Hutch)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            else -> "Active Network"
        }
    }

    private fun appendLog(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val line = "$time   $message"
        val current = tvLogOutput.text.toString()
        tvLogOutput.text = if (current.isEmpty()) line else "$current\n$line"
        scrollLog.post { scrollLog.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        super.onDestroy()
        isPinging = false
        handler.removeCallbacks(pingRunnable)
        executor.shutdownNow()
    }
}
