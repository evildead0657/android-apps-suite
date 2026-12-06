package app.suite.webview

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

class WebShellActivity : Activity() {
    companion object {
        private const val PREFS_NAME = "suite_server_prefs"
        private const val KEY_MODE = "server_mode"
        private const val KEY_LOCAL_URL = "local_url"
        private const val KEY_CLOUD_URL = "cloud_url"
        private const val REQ_FILE_CHOOSER = 1001
        private const val REQ_MEDIA_PERMS = 1002
    }

    private lateinit var webView: WebView
    private lateinit var topBar: LinearLayout
    private lateinit var statusLabel: TextView
    private lateinit var floatingSettingsButton: Button

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermissionRequest: PermissionRequest? = null
    private var pendingResources: Array<String> = emptyArray()

    private val defaultLocalUrl: String by lazy { getString(R.string.default_local_url) }
    private val defaultCloudUrl: String by lazy { getString(R.string.default_cloud_url) }
    private val allowCamera: Boolean by lazy { resources.getBoolean(R.bool.allow_camera) }
    private val allowMicrophone: Boolean by lazy { resources.getBoolean(R.bool.allow_microphone) }
    private val allowFileChooser: Boolean by lazy { resources.getBoolean(R.bool.allow_file_chooser) }

    private var activeUrl: String = ""
    private var backCallback: OnBackInvokedCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(Color.parseColor("#0F172A"))
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        topBar = buildTopBar()
        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        }
        configureWebView(webView)

        column.addView(topBar)
        column.addView(webView)
        root.addView(column)

        floatingSettingsButton = Button(this).apply {
            text = "⚙"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#AA1E293B"))
            visibility = View.GONE
            val lp = FrameLayout.LayoutParams(dp(40), dp(36), Gravity.TOP or Gravity.END)
            lp.topMargin = dp(8)
            lp.marginEnd = dp(8)
            layoutParams = lp
            setOnClickListener {
                topBar.visibility = View.VISIBLE
                visibility = View.GONE
                showServerSettingsDialog()
            }
        }
        root.addView(floatingSettingsButton)

        setContentView(root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback = OnBackInvokedCallback {
                handleBackNavigation()
            }.also { cb ->
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    cb,
                )
            }
        }

        if (savedInstanceState != null) {
            activeUrl = currentResolvedUrl()
            updateStatusText()
            webView.restoreState(savedInstanceState)
        } else {
            loadCurrentUrl()
        }
    }

    private fun buildTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(dp(10), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(42),
            )
        }

        statusLabel = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val reloadBtn = makeBarButton("↻") { webView.reload() }
        val serverBtn = makeBarButton("Server") { showServerSettingsDialog() }
        val hideBtn = makeBarButton("▲") {
            topBar.visibility = View.GONE
            floatingSettingsButton.visibility = View.VISIBLE
            Toast.makeText(this, "Tap ⚙ at top-right anytime to switch Local/Cloud URL", Toast.LENGTH_SHORT).show()
        }

        bar.addView(statusLabel)
        bar.addView(reloadBtn)
        bar.addView(serverBtn)
        bar.addView(hideBtn)
        return bar
    }

    private fun makeBarButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.parseColor("#E2E8F0"))
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(dp(8), 0, dp(8), 0)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30))
            lp.marginStart = dp(6)
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(wv: WebView) {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https") {
                    if (ServerUrlConfig.isSameOrLocalHost(uri.host, activeUrl)) {
                        return false
                    }
                }
                return tryOpenExternal(uri)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (!request.isForMainFrame) return
                val failedUrl = request.url?.toString() ?: activeUrl
                if (failedUrl.startsWith("data:")) return
                showConnectionFallback(failedUrl, error.description?.toString() ?: "Server unreachable")
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                if (!allowFileChooser) {
                    filePathCallback.onReceiveValue(null)
                    return false
                }
                this@WebShellActivity.filePathCallback?.onReceiveValue(null)
                this@WebShellActivity.filePathCallback = filePathCallback

                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    val accept = fileChooserParams.acceptTypes.filter { it.isNotBlank() }
                    type = if (accept.size == 1) accept[0] else "*/*"
                    if (accept.size > 1) {
                        putExtra(Intent.EXTRA_MIME_TYPES, accept.toTypedArray())
                    }
                    if (fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
                return try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent.createChooser(intent, "Select file"), REQ_FILE_CHOOSER)
                    true
                } catch (_: Exception) {
                    this@WebShellActivity.filePathCallback = null
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val originHost = request.origin?.host
                if (!ServerUrlConfig.isSameOrLocalHost(originHost, activeUrl)) {
                    request.deny()
                    return
                }
                val wantedAndroidPerms = mutableListOf<String>()
                val allowedWebResources = mutableListOf<String>()

                for (res in request.resources) {
                    when (res) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> if (allowCamera) {
                            allowedWebResources.add(res)
                            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                wantedAndroidPerms.add(Manifest.permission.CAMERA)
                            }
                        }
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> if (allowMicrophone) {
                            allowedWebResources.add(res)
                            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                wantedAndroidPerms.add(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                }

                if (allowedWebResources.isEmpty()) {
                    request.deny()
                    return
                }

                if (wantedAndroidPerms.isEmpty()) {
                    request.grant(allowedWebResources.toTypedArray())
                    return
                }

                pendingPermissionRequest?.deny()
                pendingPermissionRequest = request
                pendingResources = allowedWebResources.toTypedArray()
                requestPermissions(wantedAndroidPerms.distinct().toTypedArray(), REQ_MEDIA_PERMS)
            }
        }

        wv.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                Toast.makeText(this, "Unsupported download URL", Toast.LENGTH_SHORT).show()
                return@setDownloadListener
            }
            try {
                val filename = URLUtil.guessFileName(url, contentDisposition, mimetype)
                val req = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimetype)
                    addRequestHeader("User-Agent", userAgent)
                    val cookies = CookieManager.getInstance().getCookie(url)
                    if (!cookies.isNullOrBlank()) {
                        addRequestHeader("Cookie", cookies)
                    }
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
                }
                val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(req)
                Toast.makeText(this, "Downloading $filename", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun tryOpenExternal(uri: Uri): Boolean {
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (_: Exception) {
            Toast.makeText(this, "No app found for ${uri.scheme}", Toast.LENGTH_SHORT).show()
            true
        }
    }

    private fun showConnectionFallback(failedUrl: String, reason: String) {
        val safeUrl = TextUtils.htmlEncode(failedUrl)
        val safeReason = TextUtils.htmlEncode(reason)
        val safeName = TextUtils.htmlEncode(getString(R.string.app_name))
        val html = """
            <!doctype html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <style>
                body { font-family: sans-serif; background: #0f172a; color: #e2e8f0; padding: 24px; margin: 0; }
                .card { background: #1e293b; border-radius: 14px; padding: 20px; border: 1px solid #334155; }
                h2 { margin-top: 0; color: #38bdf8; }
                code { background: #0f172a; padding: 3px 6px; border-radius: 6px; color: #f8fafc; word-break: break-all; }
                .btn { display: inline-block; margin-top: 14px; background: #2563eb; color: #fff; padding: 10px 16px; border-radius: 8px; text-decoration: none; font-weight: 600; }
              </style>
            </head>
            <body>
              <div class="card">
                <h2>$safeName Offline</h2>
                <p>Server connect nahi ho paya: <code>$safeUrl</code></p>
                <p style="color:#94a3b8;font-size:13px;">Reason: $safeReason</p>
                <p>1. Agar phone par use kar rahe ho toh Termux mein local server start karo.<br>
                   2. Agar cloud par launch kar diya hai toh upar <b>Server</b> button tap karke apna custom domain URL save karo.</p>
                <a class="btn" href="$safeUrl">Retry Connection</a>
              </div>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }

    private fun currentMode(): ServerMode {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_MODE, ServerMode.LOCAL.name)
        return if (raw == ServerMode.CLOUD.name) ServerMode.CLOUD else ServerMode.LOCAL
    }

    private fun currentLocalUrl(): String {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LOCAL_URL, defaultLocalUrl) ?: defaultLocalUrl
    }

    private fun currentCloudUrl(): String {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CLOUD_URL, defaultCloudUrl) ?: defaultCloudUrl
    }

    private fun currentResolvedUrl(): String {
        return ServerUrlConfig.resolveActiveUrl(
            mode = currentMode(),
            localUrl = currentLocalUrl(),
            cloudUrl = currentCloudUrl(),
            fallbackLocalUrl = defaultLocalUrl,
        )
    }

    private fun loadCurrentUrl() {
        activeUrl = currentResolvedUrl()
        updateStatusText()
        webView.loadUrl(activeUrl)
    }

    private fun updateStatusText() {
        val modeTag = if (currentMode() == ServerMode.CLOUD && currentCloudUrl().isNotBlank()) "Cloud" else "Local"
        statusLabel.text = "${getString(R.string.app_name)} [$modeTag]"
    }

    private fun showServerSettingsDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
        }

        val modeGroup = RadioGroup(this)
        val localRadio = RadioButton(this).apply {
            text = "Local Termux Server"
            id = View.generateViewId()
        }
        val cloudRadio = RadioButton(this).apply {
            text = "Custom Cloud Domain (HTTPS)"
            id = View.generateViewId()
        }
        modeGroup.addView(localRadio)
        modeGroup.addView(cloudRadio)
        if (currentMode() == ServerMode.CLOUD) cloudRadio.isChecked = true else localRadio.isChecked = true

        val localLabel = TextView(this).apply { text = "Local URL:"; setPadding(0, dp(10), 0, dp(4)) }
        val localInput = EditText(this).apply {
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(currentLocalUrl())
            hint = defaultLocalUrl
        }

        val cloudLabel = TextView(this).apply { text = "Cloud Domain URL:"; setPadding(0, dp(10), 0, dp(4)) }
        val cloudInput = EditText(this).apply {
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(currentCloudUrl())
            hint = "https://app.yourdomain.com"
        }

        container.addView(modeGroup)
        container.addView(localLabel)
        container.addView(localInput)
        container.addView(cloudLabel)
        container.addView(cloudInput)

        AlertDialog.Builder(this)
            .setTitle("Server Connection")
            .setView(container)
            .setPositiveButton("Save & Connect") { _, _ ->
                val selectedMode = if (cloudRadio.isChecked) ServerMode.CLOUD else ServerMode.LOCAL
                val safeLocal = ServerUrlConfig.normalizeUrl(localInput.text.toString())
                val rawCloud = cloudInput.text.toString().trim()
                val safeCloud = if (rawCloud.isEmpty()) "" else ServerUrlConfig.normalizeUrl(rawCloud)

                if (safeLocal == null) {
                    Toast.makeText(this, "Invalid Local URL", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (selectedMode == ServerMode.CLOUD && safeCloud.isNullOrBlank()) {
                    Toast.makeText(this, "Enter a valid Cloud Domain URL", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (rawCloud.isNotEmpty() && safeCloud == null) {
                    Toast.makeText(this, "Invalid Cloud URL", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(KEY_MODE, selectedMode.name)
                    .putString(KEY_LOCAL_URL, safeLocal)
                    .putString(KEY_CLOUD_URL, safeCloud ?: "")
                    .apply()
                loadCurrentUrl()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    @Deprecated("Handled cleanly across API 26-35")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FILE_CHOOSER) return
        val callback = filePathCallback ?: return
        filePathCallback = null

        if (resultCode != RESULT_OK || data == null) {
            callback.onReceiveValue(null)
            return
        }

        val results = mutableListOf<Uri>()
        val clip = data.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { results.add(it) }
            }
        } else {
            data.data?.let { results.add(it) }
        }
        callback.onReceiveValue(if (results.isEmpty()) null else results.toTypedArray())
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MEDIA_PERMS) return
        val req = pendingPermissionRequest ?: return
        val desired = pendingResources
        pendingPermissionRequest = null
        pendingResources = emptyArray()

        val granted = mutableListOf<String>()
        for (res in desired) {
            val ok = when (res) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                    checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                else -> false
            }
            if (ok) granted.add(res)
        }
        if (granted.isEmpty()) req.deny() else req.grant(granted.toTypedArray())
    }

    private fun handleBackNavigation() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            finish()
        }
    }

    @Deprecated("Support API 26-32 back button")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        webView.destroy()
        super.onDestroy()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
