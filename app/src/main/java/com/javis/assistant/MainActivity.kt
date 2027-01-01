package com.javis.assistant

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var bridge: JavisBridge
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        filePathCallback?.onReceiveValue(uris.toTypedArray())
        filePathCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        webView = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        setContentView(webView)

        bridge = JavisBridge(this) { speaking ->
            runOnUiThread {
                val js = "window.onNativeSpeakingState && window.onNativeSpeakingState($speaking);"
                webView.evaluateJavascript(js, null)
            }
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webView.addJavascriptInterface(bridge, "Android")
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { request.grant(request.resources) }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                fileChooserLauncher.launch("*/*")
                return true
            }
        }

        NotificationStore.attachWebCallback { app, sender, text, packageName, canReply ->
            runOnUiThread {
                val safeApp = org.json.JSONObject.quote(app)
                val safeSender = org.json.JSONObject.quote(sender)
                val safeText = org.json.JSONObject.quote(text)
                val safePkg = org.json.JSONObject.quote(packageName)
                webView.evaluateJavascript(
                    "window.onPhoneNotification($safeApp, $safeSender, $safeText, $safePkg, $canReply);",
                    null
                )
            }
        }

        WakeWordForegroundService.onCommandCaptured = { spokenText ->
            runOnUiThread {
                val safeCmd = org.json.JSONObject.quote(spokenText)
                webView.evaluateJavascript("window.onVoiceCommand($safeCmd);", null)
            }
        }

        val wakeIntent = Intent(this, WakeWordForegroundService::class.java).apply {
            action = WakeWordForegroundService.ACTION_START
        }
        startForegroundService(wakeIntent)

        webView.loadUrl(getString(R.string.web_url))
    }

    override fun onDestroy() {
        NotificationStore.attachWebCallback(null)
        WakeWordForegroundService.onCommandCaptured = null
        bridge.destroy()
        webView.destroy()
        super.onDestroy()
    }
}
