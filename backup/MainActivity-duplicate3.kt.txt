package com.javis.assistant

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var splashOverlay: JavisOrbSplashView
    private lateinit var offlineOverlay: LinearLayout
    private lateinit var bridge: JavisBridge
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var splashDone = false
    private var hasLoadedOnce = false

    private val hideSplashRunnable = Runnable {
        splashDone = true
        splashOverlay.animate()
            .alpha(0f)
            .setDuration(420)
            .withEndAction {
                splashOverlay.stopAnimationLoop()
                splashOverlay.visibility = View.GONE
            }
            .start()
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        filePathCallback?.onReceiveValue(uris.toTypedArray())
        filePathCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyDarkSystemBars()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        splashOverlay = findViewById(R.id.splashOverlay)
        offlineOverlay = findViewById(R.id.offlineOverlay)

        // Disable pull-to-refresh reloads so accidental overscroll never resets JAVIS.
        swipeRefresh.isEnabled = false
        swipeRefresh.setOnRefreshListener { swipeRefresh.isRefreshing = false }

        findViewById<Button>(R.id.btnRetry).setOnClickListener {
            if (isNetworkAvailable()) {
                offlineOverlay.visibility = View.GONE
                webView.reload()
            } else {
                offlineOverlay.visibility = View.VISIBLE
            }
        }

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

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                hasLoadedOnce = true
                if (isNetworkAvailable()) {
                    offlineOverlay.visibility = View.GONE
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true && !hasLoadedOnce) {
                    offlineOverlay.visibility = View.VISIBLE
                }
            }
        }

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

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    moveTaskToBack(true)
                }
            }
        })

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
            splashDone = true
            splashOverlay.stopAnimationLoop()
            splashOverlay.visibility = View.GONE
        } else {
            splashOverlay.startAnimationLoop()
            mainHandler.postDelayed(hideSplashRunnable, 2500L)
            if (isNetworkAvailable()) {
                offlineOverlay.visibility = View.GONE
                webView.loadUrl(getString(R.string.web_url))
            } else {
                offlineOverlay.visibility = View.VISIBLE
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onResume() {
        super.onResume()
        applyDarkSystemBars()
        if (splashDone) {
            splashOverlay.stopAnimationLoop()
            splashOverlay.visibility = View.GONE
        } else {
            splashOverlay.startAnimationLoop()
        }
        if (!hasLoadedOnce && isNetworkAvailable()) {
            offlineOverlay.visibility = View.GONE
            webView.loadUrl(getString(R.string.web_url))
        }
    }

    override fun onPause() {
        splashOverlay.stopAnimationLoop()
        super.onPause()
    }

    private fun applyDarkSystemBars() {
        val darkColor = Color.parseColor("#05050D")
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = darkColor
        window.navigationBarColor = darkColor
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(hideSplashRunnable)
        splashOverlay.stopAnimationLoop()
        NotificationStore.attachWebCallback(null)
        WakeWordForegroundService.onCommandCaptured = null
        bridge.destroy()
        webView.destroy()
        super.onDestroy()
    }
}
