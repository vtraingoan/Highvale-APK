package com.highvale.game

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    companion object {
        private const val GAME_URL = "https://highvale.basicdough1.chatgpt.site/"
        private const val BG_COLOR = "#0B0F19"
        private const val ACCENT_COLOR = "#F59E0B"
        private const val PREF_SETTINGS = "highvale_app_prefs"
        private const val KEY_AUTO_VI = "auto_vi"
        private const val KEY_COMPACT = "compact_layout"
        private const val KEY_CANVAS_VI = "canvas_vi"
        private const val KEY_PILL_X_FRAC = "pill_x_frac"
        private const val KEY_PILL_Y_FRAC = "pill_y_frac"
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var translateManager: TranslateManager
    private lateinit var translatorJsSource: String

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private lateinit var loadingOverlay: LinearLayout
    private lateinit var errorOverlay: LinearLayout

    // Nút nổi bóng kính tinh gọn (chuyển đổi VI/EN & tinh chỉnh nhanh)
    private lateinit var floatingPill: LinearLayout
    private lateinit var pillDot: View
    private lateinit var pillLabel: TextView
    private lateinit var menuBackdrop: FrameLayout
    private lateinit var glassPanel: LinearLayout
    private lateinit var panelStatusBadge: TextView

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var backPressedTime: Long = 0L
    private var isInitialLoadFinished: Boolean = false

    private var autoViEnabled: Boolean = true
    private var compactLayoutEnabled: Boolean = true
    private var canvasViEnabled: Boolean = true

    private val uiHandler = Handler(Looper.getMainLooper())
    private val dimPillRunnable = Runnable {
        if (::floatingPill.isInitialized && menuBackdrop.visibility != View.VISIBLE) {
            floatingPill.animate().alpha(0.45f).setDuration(350L).start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences(PREF_SETTINGS, Context.MODE_PRIVATE)
        autoViEnabled = prefs.getBoolean(KEY_AUTO_VI, true)
        compactLayoutEnabled = prefs.getBoolean(KEY_COMPACT, true)
        canvasViEnabled = prefs.getBoolean(KEY_CANVAS_VI, true)

        translateManager = TranslateManager(this)
        translatorJsSource = assets.open("translator.js").bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }

        configureWindowForGaming()
        setupViews()
        configureWebView()
        setupBackHandler()

        webView.loadUrl(GAME_URL)
        schedulePillDim()
    }

    private fun configureWindowForGaming() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawableResource(R.color.bg_dark)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        requestHighestRefreshRate()
        enableImmersiveMode()
    }

    private fun requestHighestRefreshRate() {
        val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return

        val highestMode = currentDisplay.supportedModes.maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = highestMode.modeId
            preferredRefreshRate = highestMode.refreshRate
        }
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun setupViews() {
        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor(BG_COLOR))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        loadingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor(BG_COLOR))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )

            val title = TextView(this@MainActivity).apply {
                text = getString(R.string.app_name)
                textSize = 28f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.08f
                gravity = Gravity.CENTER
            }

            val subtitle = TextView(this@MainActivity).apply {
                text = "Đang tải trò chơi & bộ Việt hóa..."
                textSize = 13f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(20))
            }

            val spinner = ProgressBar(this@MainActivity).apply {
                isIndeterminate = true
            }

            addView(title)
            addView(subtitle)
            addView(spinner)
        }

        errorOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setBackgroundColor(Color.parseColor(BG_COLOR))
            setPadding(dp(32), dp(24), dp(32), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )

            val errorTitle = TextView(this@MainActivity).apply {
                text = "Không thể kết nối máy chủ game"
                textSize = 20f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }

            val errorDesc = TextView(this@MainActivity).apply {
                text = "Kiểm tra lại kết nối Wi-Fi hoặc 4G/5G rồi thử tải lại."
                textSize = 14f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(20))
            }

            val retryBg = GradientDrawable().apply {
                setColor(Color.parseColor(ACCENT_COLOR))
                cornerRadius = dp(12).toFloat()
            }

            val retryButton = Button(this@MainActivity).apply {
                text = "Tải lại game"
                isAllCaps = false
                textSize = 15f
                setTextColor(Color.parseColor("#0B0F19"))
                background = retryBg
                setPadding(dp(28), dp(12), dp(28), dp(12))
                setOnClickListener {
                    errorOverlay.visibility = View.GONE
                    loadingOverlay.alpha = 1f
                    loadingOverlay.visibility = View.VISIBLE
                    isInitialLoadFinished = false
                    webView.loadUrl(GAME_URL)
                }
            }

            addView(errorTitle)
            addView(errorDesc)
            addView(retryButton)
        }

        setupGlassFloatingControls()

        rootContainer.addView(webView)
        rootContainer.addView(loadingOverlay)
        rootContainer.addView(errorOverlay)
        rootContainer.addView(floatingPill)
        rootContainer.addView(menuBackdrop)
        setContentView(rootContainer)

        rootContainer.post { restorePillPosition() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupGlassFloatingControls() {
        // Viên thuốc nổi bóng kính trong suốt nhỏ gọn (kéo thả được, tự mờ khi chơi)
        val pillBg = GradientDrawable().apply {
            setColor(Color.parseColor("#A60F172A"))
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
        }

        floatingPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg
            elevation = dp(6).toFloat()
            visibility = View.INVISIBLE
            alpha = 0f
            setPadding(dp(10), dp(6), dp(11), dp(6))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        pillDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginEnd = dp(6)
            }
        }

        pillLabel = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            letterSpacing = 0.05f
        }

        floatingPill.addView(pillDot)
        floatingPill.addView(pillLabel)

        // Kéo thả mượt + chạm mở bảng tinh gọn
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0f
        var startY = 0f
        var moved = false

        floatingPill.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    uiHandler.removeCallbacks(dimPillRunnable)
                    v.animate().alpha(1f).setDuration(120L).start()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = v.x
                    startY = v.y
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                    }
                    if (moved) {
                        val maxX = (rootContainer.width - v.width - dp(8)).coerceAtLeast(dp(8))
                        val maxY = (rootContainer.height - v.height - dp(8)).coerceAtLeast(dp(8))
                        v.x = (startX + dx).coerceIn(dp(8).toFloat(), maxX.toFloat())
                        v.y = (startY + dy).coerceIn(dp(8).toFloat(), maxY.toFloat())
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!moved && event.actionMasked == MotionEvent.ACTION_UP) {
                        openGlassMenu()
                    } else {
                        snapPillToEdge()
                    }
                    schedulePillDim()
                    true
                }

                else -> false
            }
        }

        // Nền bấm ngoài để đóng nhanh bảng cài đặt
        menuBackdrop = FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#4D000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { closeGlassMenu() }
        }

        // Bảng tinh gọn kiểu bóng kính trong suốt
        val panelBg = GradientDrawable().apply {
            setColor(Color.parseColor("#D90F172A"))
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.parseColor("#40FFFFFF"))
        }

        glassPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg
            elevation = dp(12).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true
            layoutParams = FrameLayout.LayoutParams(
                dp(270),
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }

        val panelTitle = TextView(this).apply {
            text = "Highvale • Việt hóa"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        panelStatusBadge = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }

        headerRow.addView(panelTitle)
        headerRow.addView(panelStatusBadge)
        glassPanel.addView(headerRow)

        glassPanel.addView(createDivider())

        glassPanel.addView(
            createToggleRow(
                title = "Tự dịch Tiếng Việt",
                subtitle = "Dịch trực tiếp menu, hội thoại, HUD",
                checked = autoViEnabled
            ) { isChecked ->
                autoViEnabled = isChecked
                prefs.edit().putBoolean(KEY_AUTO_VI, isChecked).apply()
                updatePillAppearance()
                pushConfigToWeb()
            }
        )

        glassPanel.addView(
            createToggleRow(
                title = "Bố trí tinh gọn",
                subtitle = "Tự co cỡ chữ tránh tràn nút/khung",
                checked = compactLayoutEnabled
            ) { isChecked ->
                compactLayoutEnabled = isChecked
                prefs.edit().putBoolean(KEY_COMPACT, isChecked).apply()
                pushConfigToWeb()
            }
        )

        glassPanel.addView(
            createToggleRow(
                title = "Dịch chữ đồ họa (Canvas)",
                subtitle = "Hỗ trợ chữ vẽ trực tiếp trong game",
                checked = canvasViEnabled
            ) { isChecked ->
                canvasViEnabled = isChecked
                prefs.edit().putBoolean(KEY_CANVAS_VI, isChecked).apply()
                pushConfigToWeb()
            }
        )

        glassPanel.addView(createDivider())

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }

        val rescanBtn = createGlassActionButton("Dịch lại", primary = true) {
            closeGlassMenu()
            evalJs("window.__HV_TR__ && window.__HV_TR__.rescan();")
            Toast.makeText(this, "Đang quét & dịch lại màn hình", Toast.LENGTH_SHORT).show()
        }

        val reloadBtn = createGlassActionButton("Tải lại", primary = false) {
            closeGlassMenu()
            loadingOverlay.alpha = 1f
            loadingOverlay.visibility = View.VISIBLE
            isInitialLoadFinished = false
            webView.reload()
        }

        val clearBtn = createGlassActionButton("Xóa đệm", primary = false) {
            closeGlassMenu()
            translateManager.clearCache()
            val glossaryJson = escapeForJsEval(translateManager.getInitialCacheJson())
            evalJs("window.__HV_TR__ && window.__HV_TR__.clearClientCache($glossaryJson);")
            Toast.makeText(this, "Đã làm mới bộ nhớ dịch", Toast.LENGTH_SHORT).show()
        }

        val lpBtn = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        actionRow.addView(rescanBtn, LinearLayout.LayoutParams(lpBtn).apply { marginEnd = dp(6) })
        actionRow.addView(reloadBtn, LinearLayout.LayoutParams(lpBtn).apply { marginEnd = dp(6) })
        actionRow.addView(clearBtn, LinearLayout.LayoutParams(lpBtn))
        glassPanel.addView(actionRow)

        menuBackdrop.addView(glassPanel)
        updatePillAppearance()
    }

    private fun createDivider(): View {
        return View(this).apply {
            setBackgroundColor(Color.parseColor("#26FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(2)
            }
        }
    }

    private fun createToggleRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onChanged: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }

        val titleView = TextView(this).apply {
            text = title
            textSize = 13.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }

        val subView = TextView(this).apply {
            text = subtitle
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        }

        textCol.addView(titleView)
        textCol.addView(subView)

        val toggle = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        }

        row.addView(textCol)
        row.addView(toggle)
        return row
    }

    private fun createGlassActionButton(
        label: String,
        primary: Boolean,
        onClick: () -> Unit
    ): TextView {
        val bg = GradientDrawable().apply {
            setColor(
                if (primary) Color.parseColor(ACCENT_COLOR)
                else Color.parseColor("#24FFFFFF")
            )
            cornerRadius = dp(10).toFloat()
            if (!primary) {
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
        }
        return TextView(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.parseColor("#0B0F19") else Color.WHITE)
            background = bg
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { onClick() }
        }
    }

    private fun updatePillAppearance() {
        val dotColor = if (autoViEnabled) "#10B981" else "#94A3B8"
        pillDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(dotColor))
        }
        pillLabel.text = if (autoViEnabled) "VI" else "EN"

        val badgeBg = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(
                if (autoViEnabled) Color.parseColor("#2E10B981")
                else Color.parseColor("#2E94A3B8")
            )
        }
        panelStatusBadge.background = badgeBg
        panelStatusBadge.setTextColor(
            if (autoViEnabled) Color.parseColor("#6EE7B7") else Color.parseColor("#CBD5E1")
        )
        panelStatusBadge.text = if (autoViEnabled) "Đang bật VI" else "Bản gốc EN"
    }

    private fun openGlassMenu() {
        uiHandler.removeCallbacks(dimPillRunnable)
        floatingPill.alpha = 1f
        menuBackdrop.alpha = 0f
        menuBackdrop.visibility = View.VISIBLE
        menuBackdrop.animate().alpha(1f).setDuration(160L).start()
    }

    private fun closeGlassMenu() {
        menuBackdrop.animate()
            .alpha(0f)
            .setDuration(140L)
            .withEndAction {
                menuBackdrop.visibility = View.GONE
                enableImmersiveMode()
                schedulePillDim()
            }
            .start()
    }

    private fun snapPillToEdge() {
        val totalW = rootContainer.width
        val totalH = rootContainer.height
        if (totalW <= 0 || totalH <= 0) return

        val margin = dp(10).toFloat()
        val center = floatingPill.x + floatingPill.width / 2f
        val targetX = if (center < totalW / 2f) {
            margin
        } else {
            (totalW - floatingPill.width - margin).coerceAtLeast(margin)
        }
        val targetY = floatingPill.y.coerceIn(
            margin,
            (totalH - floatingPill.height - margin).coerceAtLeast(margin)
        )

        floatingPill.animate()
            .x(targetX)
            .y(targetY)
            .setDuration(180L)
            .start()

        prefs.edit()
            .putFloat(KEY_PILL_X_FRAC, targetX / totalW.toFloat())
            .putFloat(KEY_PILL_Y_FRAC, targetY / totalH.toFloat())
            .apply()
    }

    private fun restorePillPosition() {
        val totalW = rootContainer.width
        val totalH = rootContainer.height
        if (totalW <= 0 || totalH <= 0) return

        val margin = dp(12).toFloat()
        val savedXFrac = prefs.getFloat(KEY_PILL_X_FRAC, -1f)
        val savedYFrac = prefs.getFloat(KEY_PILL_Y_FRAC, -1f)

        val x = if (savedXFrac >= 0f) {
            (savedXFrac * totalW).coerceIn(margin, (totalW - floatingPill.width - margin).coerceAtLeast(margin))
        } else {
            (totalW - floatingPill.width - dp(16)).coerceAtLeast(dp(12)).toFloat()
        }
        val y = if (savedYFrac >= 0f) {
            (savedYFrac * totalH).coerceIn(margin, (totalH - floatingPill.height - margin).coerceAtLeast(margin))
        } else {
            dp(12).toFloat()
        }

        floatingPill.x = x
        floatingPill.y = y
    }

    private fun schedulePillDim() {
        uiHandler.removeCallbacks(dimPillRunnable)
        uiHandler.postDelayed(dimPillRunnable, 3000L)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.apply {
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            setBackgroundColor(Color.parseColor(BG_COLOR))

            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            isHapticFeedbackEnabled = false
            isLongClickable = false
            setOnLongClickListener { true }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }

            addJavascriptInterface(TranslateBridge(), "AndroidTranslator")

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                allowFileAccess = true
                allowContentAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                offscreenPreRaster = true
                textZoom = 100
                javaScriptCanOpenWindowsAutomatically = false
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    injectTranslatorEngine()
                    hideLoadingOverlay()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        loadingOverlay.visibility = View.GONE
                        errorOverlay.visibility = View.VISIBLE
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    recreate()
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (newProgress >= 60) {
                        injectTranslatorEngine()
                    }
                    if (newProgress >= 90) {
                        hideLoadingOverlay()
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (customView != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customView = view
                    customViewCallback = callback
                    rootContainer.addView(
                        view,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                    enableImmersiveMode()
                }

                override fun onHideCustomView() {
                    customView?.let { rootContainer.removeView(it) }
                    customView = null
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    enableImmersiveMode()
                }
            }
        }
    }

    private fun injectTranslatorEngine() {
        val configJson = JSONObject().apply {
            put("enabled", autoViEnabled)
            put("compact", compactLayoutEnabled)
            put("canvasEnabled", canvasViEnabled)
        }.toString()
        val cacheJson = escapeForJsEval(translateManager.getInitialCacheJson())
        val bootCall = "$translatorJsSource\nwindow.__HV_TR__ && window.__HV_TR__.init($configJson, $cacheJson);"
        evalJs(bootCall)
    }

    private fun pushConfigToWeb() {
        val configJson = JSONObject().apply {
            put("enabled", autoViEnabled)
            put("compact", compactLayoutEnabled)
            put("canvasEnabled", canvasViEnabled)
        }.toString()
        evalJs("window.__HV_TR__ && window.__HV_TR__.setConfig($configJson);")
    }

    private fun evalJs(script: String) {
        if (!::webView.isInitialized) return
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                webView.evaluateJavascript(script, null)
            }
        }
    }

    private fun escapeForJsEval(json: String): String {
        return json
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
    }

    inner class TranslateBridge {
        @JavascriptInterface
        fun translateBatch(reqId: Int, jsonArrayStr: String) {
            val items = ArrayList<String>()
            try {
                val arr = JSONArray(jsonArrayStr)
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "")
                    if (s.isNotBlank()) items.add(s)
                }
            } catch (_: Exception) {
                return
            }

            translateManager.translateBatchAsync(items) { resultMap ->
                val obj = JSONObject()
                for ((k, v) in resultMap) {
                    obj.put(k, v)
                }
                val safeJson = escapeForJsEval(obj.toString())
                evalJs("window.__HV_TR__ && window.__HV_TR__.onBatchResult($reqId, $safeJson);")
            }
        }
    }

    private fun hideLoadingOverlay() {
        if (isInitialLoadFinished) return
        isInitialLoadFinished = true
        loadingOverlay.animate()
            .alpha(0f)
            .setDuration(250L)
            .withEndAction { loadingOverlay.visibility = View.GONE }
            .start()
        if (floatingPill.visibility != View.VISIBLE) {
            floatingPill.visibility = View.VISIBLE
            restorePillPosition()
            floatingPill.animate().alpha(0.9f).setDuration(250L).start()
            schedulePillDim()
        }
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (menuBackdrop.visibility == View.VISIBLE) {
                    closeGlassMenu()
                    return
                }
                if (customView != null) {
                    webView.webChromeClient?.onHideCustomView()
                    return
                }
                val now = System.currentTimeMillis()
                if (backPressedTime + 2000L > now) {
                    finish()
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "Nhấn lần nữa để thoát Highvale",
                        Toast.LENGTH_SHORT
                    ).show()
                    backPressedTime = now
                }
            }
        })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveMode()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) {
            webView.onResume()
            webView.resumeTimers()
        }
        enableImmersiveMode()
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        translateManager.flushCacheToDisk()
        if (::webView.isInitialized) {
            webView.onPause()
            webView.pauseTimers()
        }
        super.onPause()
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        translateManager.shutdown()
        if (::webView.isInitialized) {
            rootContainer.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
