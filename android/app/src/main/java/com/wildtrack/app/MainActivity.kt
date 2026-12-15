package com.wildtrack.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.progressindicator.LinearProgressIndicator

/**
 * WildTrack for Android: shows the WildTrack website (https://wildtrack-lq88.onrender.com)
 * in a full-screen WebView, and connects the website's "Locate Me" button to the phone's GPS.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var progress: LinearProgressIndicator
    private lateinit var loadingView: View
    private lateinit var loadingText: TextView
    private lateinit var errorView: View

    private val siteUri: Uri = Uri.parse(BuildConfig.SITE_URL)
    private val handler = Handler(Looper.getMainLooper())
    private var firstPageShown = false
    private var mainFrameFailed = false

    /** The website asked for the location and we are waiting for the user's answer. */
    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.any { it }
        pendingGeoCallback?.invoke(pendingGeoOrigin, granted, false)
        pendingGeoOrigin = null
        pendingGeoCallback = null
        if (!granted) Toast.makeText(this, R.string.location_denied, Toast.LENGTH_LONG).show()
    }

    private val slowServerMessage = Runnable { loadingText.setText(R.string.loading_slow) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.web_view)
        swipeRefresh = findViewById(R.id.swipe_refresh)
        progress = findViewById(R.id.progress)
        loadingView = findViewById(R.id.loading_view)
        loadingText = findViewById(R.id.loading_text)
        errorView = findViewById(R.id.error_view)

        setUpWebView()

        swipeRefresh.setColorSchemeResources(R.color.green_600)
        swipeRefresh.setOnRefreshListener { webView.reload() }
        // Pull-to-refresh only at the top of the page, so dragging the map doesn't reload it.
        swipeRefresh.setOnChildScrollUpCallback { _, _ -> webView.scrollY > 0 || isMapPage() }

        findViewById<View>(R.id.retry_button).setOnClickListener {
            errorView.visibility = View.GONE
            if (!firstPageShown) showLoading()
            webView.reload()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        if (savedInstanceState != null && webView.restoreState(savedInstanceState) != null) {
            hideLoading()
        } else {
            showLoading()
            webView.loadUrl(BuildConfig.SITE_URL)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setUpWebView() {
        with(webView.settings) {
            javaScriptEnabled = true          // the map and searches are JavaScript
            domStorageEnabled = true          // the site keeps small settings in localStorage
            setGeolocationEnabled(true)       // "Locate Me"
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = true
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                // WildTrack pages stay in the app; GBIF, Wikipedia, etc. open in the browser.
                if (isWildTrackPage(uri)) return false
                openOutside(uri)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                mainFrameFailed = false
            }

            override fun onPageFinished(view: WebView, url: String?) {
                swipeRefresh.isRefreshing = false
                if (!mainFrameFailed) {
                    firstPageShown = true
                    hideLoading()
                    errorView.visibility = View.GONE
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                // Only the page itself matters; a missing photo shouldn't show the error screen.
                if (request.isForMainFrame) {
                    mainFrameFailed = true
                    swipeRefresh.isRefreshing = false
                    hideLoading()
                    errorView.visibility = View.VISIBLE
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.setProgressCompat(newProgress, true)
                progress.visibility = if (newProgress < 100) View.VISIBLE else View.INVISIBLE
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                if (hasLocationPermission()) {
                    callback.invoke(origin, true, false)
                } else {
                    pendingGeoOrigin = origin
                    pendingGeoCallback = callback
                    locationPermission.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }
        }
    }

    private fun isWildTrackPage(uri: Uri): Boolean =
        uri.host.equals(siteUri.host, ignoreCase = true) &&
            (uri.scheme == "https" || uri.scheme == "http")

    /** The map page handles its own dragging, so pull-to-refresh is off there. */
    private fun isMapPage(): Boolean {
        val path = Uri.parse(webView.url ?: return false).path ?: return false
        return !path.contains("encyclopedia")
    }

    private fun openOutside(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun showLoading() {
        loadingText.setText(R.string.loading)
        loadingView.visibility = View.VISIBLE
        handler.removeCallbacks(slowServerMessage)
        handler.postDelayed(slowServerMessage, 6_000)
    }

    private fun hideLoading() {
        handler.removeCallbacks(slowServerMessage)
        loadingView.visibility = View.GONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(slowServerMessage)
        webView.destroy()
        super.onDestroy()
    }
}
