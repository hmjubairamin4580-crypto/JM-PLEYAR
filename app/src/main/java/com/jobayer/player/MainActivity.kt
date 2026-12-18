package com.jobayer.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray

class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var picked = JSONArray()
    private var pipAuto = false

    private val chooser = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        val list = ArrayList<Uri>()
        val d = r.data
        if (r.resultCode == RESULT_OK && d != null) {
            val clip = d.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) list.add(clip.getItemAt(i).uri)
            } else {
                d.data?.let { list.add(it) }
            }
        }
        picked = JSONArray()
        for (u in list) {
            try {
                contentResolver.takePersistableUriPermission(
                    u, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) { }
            picked.put(u.toString())
        }
        fileCallback?.onReceiveValue(
            if (list.isEmpty()) null else list.toTypedArray()
        )
        fileCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                w: WebView?,
                cb: ValueCallback<Array<Uri>>?,
                p: FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = cb
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                chooser.launch(i)
                return true
            }
        }

        web.addJavascriptInterface(Bridge(), "Android")
        web.loadUrl("file:///android_asset/index.html")
    }

    inner class Bridge {
        @JavascriptInterface
        fun lastPicked(): String = picked.toString()

        @JavascriptInterface
        fun setPipAuto(on: Boolean) { pipAuto = on }

        @JavascriptInterface
        fun enterPip() { runOnUiThread { goPip() } }

        @JavascriptInterface
        fun startFloat(uri: String, pos: Long) {
            runOnUiThread {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(
                        this@MainActivity,
                        "JOBAYER PLAYER চালু করুন, তারপর আবার চাপুন",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    startService(
                        Intent(this@MainActivity, FloatService::class.java)
                            .putExtra("uri", uri)
                            .putExtra("pos", pos)
                    )
                    moveTaskToBack(true)
                }
            }
        }
    }

    private fun goPip() {
        enterPictureInPictureMode(
            PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
        )
    }

    override fun onUserLeaveHint() {
        if (pipAuto) goPip()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        web.evaluateJavascript("onPip($isInPictureInPictureMode)", null)
    }
}
