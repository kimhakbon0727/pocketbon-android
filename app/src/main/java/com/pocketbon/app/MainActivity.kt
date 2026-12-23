package com.pocketbon.app

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.webkit.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    lateinit var web: WebView
    private val roleQueue = ArrayDeque<String>()
    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { nextRole() }
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private val fileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        fileCb?.onReceiveValue(if (r.resultCode == RESULT_OK && d != null) WebChromeClient.FileChooserParams.parseResult(r.resultCode, d) else null)
        fileCb = null
    }
    /** 알람음 고르기 (시스템 벨소리 선택 화면) → 결과를 시계 화면(JS)으로 돌려준다 */
    private val soundLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != RESULT_OK) return@registerForActivityResult
        @Suppress("DEPRECATION")
        val picked: Uri? = if (Build.VERSION.SDK_INT >= 33) r.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            else r.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val uri = if (picked == null || picked == Settings.System.DEFAULT_ALARM_ALERT_URI) null else picked   // 기본 알람음은 빈 값으로 저장
        val title = if (uri == null) "기본 알람음" else try { RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: "" } catch (e: Exception) { "" }
        web.evaluateJavascript("window.onSoundPicked&&onSoundPicked(" + JSONObject.quote(uri?.toString() ?: "") + "," + JSONObject.quote(title) + ")", null)
    }
    /** 음성인식 (폰의 기본 음성 입력 화면) → 알아들은 후보 문장들을 화면(JS)으로 돌려준다 */
    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val list = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) ?: return@registerForActivityResult
        web.evaluateJavascript("window.onVoiceResult&&onVoiceResult(" + JSONArray(list).toString() + ")", null)
    }
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val loader = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this)
        setContentView(web)
        web.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false; setGeolocationEnabled(true)
        }
        web.addJavascriptInterface(Bridge(this), "Android")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) = loader.shouldInterceptRequest(r.url)
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val u = r.url
                if (u.host == "appassets.androidplatform.net") return false
                if (u.scheme == "tel") { Bridge(this@MainActivity).call(u.schemeSpecificPart); return true }
                try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (e: Exception) {}
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(o: String, cb: GeolocationPermissions.Callback) { cb.invoke(o, true, false) }
            override fun onShowFileChooser(w: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                return try {
                    fileLauncher.launch(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")); true
                } catch (e: Exception) { fileCb = null; false }
            }
            override fun onPermissionRequest(r: PermissionRequest) { runOnUiThread { r.grant(r.resources) } }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // 열려 있는 창(메뉴 관리, 즐겨찾기 등)이 있으면 그것부터 닫는다
                web.evaluateJavascript("(function(){return (window.pbBack && pbBack()) ? 1 : 0})()") { r ->
                    if (r != "1") { if (web.canGoBack()) web.goBack() else finish() }
                }
            }
        })
        askPerms()
        web.loadUrl(urlFrom(intent))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        web.loadUrl(urlFrom(intent))
    }

    private fun urlFrom(i: Intent?) = "https://appassets.androidplatform.net/" + (i?.getStringExtra("page") ?: "assets/index.html")

    fun askPerms() {
        permLauncher.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_PHONE_STATE, Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS,
            Manifest.permission.POST_NOTIFICATIONS))
    }

    fun pickRingtone(cur: String) {
        val existing = if (cur.isEmpty()) Settings.System.DEFAULT_ALARM_ALERT_URI else Uri.parse(cur)
        try {
            soundLauncher.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "알람음"))
        } catch (e: Exception) {}
    }

    fun startVoice() {
        try {
            voiceLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "말씀하세요"))
        } catch (e: ActivityNotFoundException) {
            web.evaluateJavascript("window.onVoiceUnavailable&&onVoiceUnavailable()", null)
        }
    }

    fun hasRole(r: String) = getSystemService(RoleManager::class.java).isRoleHeld(r)

    fun requestRoles() {
        val rm = getSystemService(RoleManager::class.java)
        roleQueue.clear()
        listOf(RoleManager.ROLE_DIALER, RoleManager.ROLE_SMS).filter { rm.isRoleAvailable(it) && !rm.isRoleHeld(it) }.forEach { roleQueue.add(it) }
        nextRole()
    }

    private fun nextRole() {
        val r = roleQueue.removeFirstOrNull()
        if (r == null) { web.evaluateJavascript("window.onRolesChanged&&onRolesChanged()", null); return }
        roleLauncher.launch(getSystemService(RoleManager::class.java).createRequestRoleIntent(r))
    }
}
