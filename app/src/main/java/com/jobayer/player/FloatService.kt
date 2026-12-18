package com.jobayer.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import kotlin.math.abs

class FloatService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private var root: FrameLayout? = null
    private var full = false
    private var saved = IntArray(4)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        startFg()
        val uri = i?.getStringExtra("uri")
        val pos = i?.getLongExtra("pos", 0L) ?: 0L
        if (uri != null) show(Uri.parse(uri), pos.toInt())
        return START_NOT_STICKY
    }

    private fun startFg() {
        val ch = NotificationChannel(
            "float", "Floating player", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        val n = Notification.Builder(this, "float")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("JOBAYER PLAYER")
            .setContentText("ভাসমান প্লেয়ার চলছে")
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, n)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun btn(t: String, click: () -> Unit): TextView = TextView(this).apply {
        text = t
        textSize = 18f
        setTextColor(0xFF00E5FF.toInt())
        setPadding(dp(10), dp(4), dp(10), dp(4))
        setOnClickListener { click() }
    }

    private fun show(uri: Uri, pos: Int) {
        removeView()
        val sw = resources.displayMetrics.widthPixels
        val sh = resources.displayMetrics.heightPixels

        lp = WindowManager.LayoutParams(
            dp(260), dp(160),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = dp(20)
        lp.y = dp(100)

        val r = FrameLayout(this)
        r.setBackgroundColor(0xFF000000.toInt())

        val v = VideoView(this)
        r.addView(
            v,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        )

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER
        bar.setBackgroundColor(0x99000000.toInt())
        bar.setPadding(0, 0, dp(36), 0)

        val playBtn = btn("⏸") {}
        playBtn.setOnClickListener {
            if (v.isPlaying) {
                v.pause()
                playBtn.text = "▶"
            } else {
                v.start()
                playBtn.text = "⏸"
            }
        }
        bar.addView(btn("⏪") { v.seekTo(maxOf(0, v.currentPosition - 10000)) })
        bar.addView(playBtn)
        bar.addView(btn("⏩") { v.seekTo(v.currentPosition + 10000) })
        bar.addView(btn("⛶") {
            if (!full) {
                saved = intArrayOf(lp.x, lp.y, lp.width, lp.height)
                lp.x = 0
                lp.y = 0
                lp.width = sw
                lp.height = sh
            } else {
                lp.x = saved[0]
                lp.y = saved[1]
                lp.width = saved[2]
                lp.height = saved[3]
            }
            full = !full
            wm.updateViewLayout(r, lp)
        })
        bar.addView(btn("✕") { stopSelf() })
        r.addView(
            bar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        val handle = TextView(this)
        handle.text = "◢"
        handle.textSize = 20f
        handle.gravity = Gravity.CENTER
        handle.setTextColor(0xFFB026FF.toInt())
        r.addView(
            handle,
            FrameLayout.LayoutParams(dp(36), dp(36), Gravity.BOTTOM or Gravity.END)
        )

        // Drag + tap to show/hide controls
        var dx = 0f
        var dy = 0f
        var sx = 0
        var sy = 0
        var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    dx = e.rawX
                    dy = e.rawY
                    sx = lp.x
                    sy = lp.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val ox = (e.rawX - dx).toInt()
                    val oy = (e.rawY - dy).toInt()
                    if (abs(ox) > 10 || abs(oy) > 10) moved = true
                    if (moved && !full) {
                        lp.x = sx + ox
                        lp.y = sy + oy
                        wm.updateViewLayout(r, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val vis = if (bar.visibility == android.view.View.VISIBLE)
                            android.view.View.GONE else android.view.View.VISIBLE
                        bar.visibility = vis
                        handle.visibility = vis
                    }
                }
            }
            true
        }

        // Resize
        var rx = 0f
        var ry = 0f
        var w0 = 0
        var h0 = 0
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    rx = e.rawX
                    ry = e.rawY
                    w0 = lp.width
                    h0 = lp.height
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.width = (w0 + (e.rawX - rx)).toInt().coerceIn(dp(160), sw)
                    lp.height = (h0 + (e.rawY - ry)).toInt().coerceIn(dp(100), sh)
                    wm.updateViewLayout(r, lp)
                }
            }
            true
        }

        v.setVideoURI(uri)
        v.setOnPreparedListener {
            if (pos > 0) v.seekTo(pos)
            v.start()
        }
        v.setOnCompletionListener { playBtn.text = "▶" }

        wm.addView(r, lp)
        root = r
    }

    private fun removeView() {
        try {
            root?.let { wm.removeView(it) }
        } catch (e: Exception) { }
        root = null
        full = false
    }

    override fun onDestroy() {
        removeView()
        super.onDestroy()
    }
}
