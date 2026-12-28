package com.nia.mylog

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import android.webkit.WebViewClient
import org.json.JSONObject

/**
  * 마이로그: 앱 안에 들어 있는 웹 화면(assets/index.html)을 보여주는 화면 하나짜리 앱이에요.
 * 기록은 이 휴대폰의 앱 저장소(localStorage)에만 남고, 백업 파일은 사용자가 고른 곳에 저장해요.
 */
class MainActivity : ComponentActivity() {

    private lateinit var web: WebView
    private lateinit var adBar: AdBar
    private var pendingBackup: String? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    // 위젯의 + 버튼이나 앱 아이콘 바로가기로 열렸을 때 화면이 가져갈 할 일 ("quickadd")
    @Volatile private var launchAction: String? = null

    private fun actionOf(i: Intent?): String? =
        if (i?.action == TodayWidget.ACTION_QUICK_ADD) "quickadd" else null

    // 백업 저장: 안드로이드의 "다른 이름으로 저장" 화면을 열어요.
    private val createBackup =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val data = pendingBackup
            pendingBackup = null
            if (uri == null || data == null) return@registerForActivityResult
            val ok = runCatching {
                contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray(Charsets.UTF_8)) }
                    ?: error("no stream")
            }.isSuccess
            toastInPage(if (ok) "백업 파일을 저장했어요" else "백업 파일을 저장하지 못했어요")
            // 백업한 날을 기억해서 한 달 뒤에 "백업해 둘까요?"를 다시 띄워요.
            if (ok) web.evaluateJavascript("window.bujoBackupDone && window.bujoBackupDone()", null)
        }

    // 백업 불러오기: 웹 화면의 파일 선택 버튼이 이 화면을 열어요.
    private val openBackup =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
            fileCallback = null
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val paper = if (dark) Color.BLACK else Color.WHITE
        window.decorView.setBackgroundColor(paper)

        web = WebView(this)
        web.setBackgroundColor(paper)
        // [앱 화면 / 배너 광고]를 위아래로 나눠요. 글을 쓰는 동안은 광고가 숨어요.
        adBar = AdBar.attach(this, web, web, AD_UNIT, "true", paper, false)
        val screen = adBar.column()
        setContentView(screen)

        // 상태 표시줄, 내비게이션 바, 키보드에 화면이 가려지지 않게 여백을 줘요.
        ViewCompat.setOnApplyWindowInsetsListener(screen) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        // 앱 안의 파일을 https 주소처럼 읽어서, 저장소(localStorage)가 안정적으로 유지되게 해요.
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            textZoom = 100
        }
        web.addJavascriptInterface(Bridge(), "AndroidBridge")

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.host == APP_HOST) return false
                // 바깥 링크는 브라우저로 열어요.
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (e: ActivityNotFoundException) {
                }
                return true
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    true
                } catch (e: ActivityNotFoundException) {
                    fileCallback = null
                    false
                }
            }
        }

        // 뒤로 가기: 열린 창 닫기 → 첫 페이지로 → 앱 닫기 순서예요.
        onBackPressedDispatcher.addCallback(this) {
            web.evaluateJavascript("window.bujoBack ? String(window.bujoBack()) : 'false'") { result ->
                if (result != "\"true\"") {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        }

        launchAction = actionOf(intent)

        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) {
            web.loadUrl("https://$APP_HOST/assets/index.html")
        }
    }

    // 앱이 이미 열려 있을 때 위젯의 + 버튼이나 바로가기를 누른 경우
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val action = actionOf(intent) ?: return
        launchAction = action
        web.evaluateJavascript("window.bujoLaunch && window.bujoLaunch()", null)
    }

    override fun onResume() {
        super.onResume()
        if (::adBar.isInitialized) adBar.resume()
        // 위젯에서 체크한 것을 앱 기록에 반영해요. (앱이 막 켜질 때는 화면 쪽이 직접 가져가요)
        if (::web.isInitialized) {
            web.evaluateJavascript("window.bujoWidgetChanged && window.bujoWidgetChanged()", null)
        }
    }

    override fun onPause() {
        adBar.pause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onDestroy() {
        fileCallback?.onReceiveValue(null)
        fileCallback = null
        adBar.destroy()
        web.destroy()
        super.onDestroy()
    }

    private fun toastInPage(message: String) {
        web.evaluateJavascript("window.bujoToast && window.bujoToast(${JSONObject.quote(message)})", null)
    }

    /** 웹 화면에서 부르는 함수들 */
    inner class Bridge {
        /** 바로가기로 열렸으면 그 할 일을 한 번만 넘겨줘요. */
        @JavascriptInterface
        fun takeLaunchAction(): String {
            val a = launchAction ?: ""
            launchAction = null
            return a
        }

        /** 오늘~모레 목록을 받아서 홈 화면 위젯을 다시 그려요. */
        @JavascriptInterface
        fun updateWidget(json: String) {
            WidgetStore.saveSnapshot(applicationContext, json)
            TodayWidget.refreshAll(applicationContext)
        }

        /** 위젯에서 체크한 것들을 넘겨주고 비워요. */
        @JavascriptInterface
        fun takeWidgetChanges(): String = WidgetStore.takePending(applicationContext)

        @JavascriptInterface
        fun saveBackup(fileName: String, json: String) {
            runOnUiThread {
                pendingBackup = json
                try {
                    createBackup.launch(fileName)
                } catch (e: ActivityNotFoundException) {
                    pendingBackup = null
                    toastInPage("이 기기에서는 파일을 저장할 수 없어요")
                }
            }
        }
    }

    private companion object {
        /** 진짜 배너 광고 단위 ID (AdMob). 출시용 빌드에서만 쓰고, ▶로 실행하면 테스트 광고가 나와요. */
        const val AD_UNIT = "ca-app-pub-2486517051650098/5261139223"
        const val APP_HOST = "appassets.androidplatform.net"
    }
}
