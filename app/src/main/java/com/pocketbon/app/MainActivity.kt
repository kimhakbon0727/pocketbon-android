package com.pocketbon.app

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Bitmap
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebViewAssetLoader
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
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    // 알람/전화 버튼: 평소엔 버튼 하나만 보이고, 누르면 위로 펼쳐지는 스피드 다이얼
    private val fab = """(function(){if(document.getElementById('pb-fab'))return;
var B='position:fixed;z-index:99999;display:flex;align-items:center;justify-content:center;border-radius:50%;background:#7c6fff;color:#fff;text-decoration:none;box-shadow:0 4px 12px rgba(0,0,0,.4);border:none;padding:0;cursor:pointer;-webkit-tap-highlight-color:transparent;';
var L='position:fixed;z-index:99999;right:80px;padding:5px 12px;border-radius:12px;background:#252540;color:#f0f0ff;font-size:13px;box-shadow:0 2px 8px rgba(0,0,0,.4);text-decoration:none;';
var open=false,items=[];
var scrim=document.createElement('div');scrim.id='pb-scrim';
scrim.style.cssText='position:fixed;left:0;top:0;right:0;bottom:0;z-index:99997;background:rgba(0,0,0,.55);display:none';
document.body.appendChild(scrim);
var main=document.createElement('button');main.id='pb-fab';main.type='button';main.setAttribute('aria-label','\uBE60\uB978 \uC2E4\uD589');main.setAttribute('aria-expanded','false');
main.textContent='+';
main.style.cssText=B+'right:16px;bottom:24px;width:52px;height:52px;font-size:30px;line-height:1;transition:transform .2s;';
document.body.appendChild(main);
function mk(id,href,icon,label,bottom,fn){
  var a=document.createElement('a');a.id=id;a.href=href||'#';a.textContent=icon;a.setAttribute('aria-label',label);
  a.style.cssText=B+'right:20px;bottom:'+bottom+'px;width:44px;height:44px;font-size:20px;display:none;';
  var t=document.createElement('a');t.href=href||'#';t.textContent=label;
  t.style.cssText=L+'bottom:'+(bottom+10)+'px;display:none;';
  if(fn){var go=function(e){e.preventDefault();set(false);fn();};a.addEventListener('click',go);t.addEventListener('click',go);}
  document.body.appendChild(t);document.body.appendChild(a);items.push(a,t);
}
mk('pb-fab-alarm','/assets/clock.html','\u23F0','\uC54C\uB78C',90);
mk('pb-fab-phone','/assets/phone.html','\uD83D\uDCDE','\uC804\uD654',148);
mk('pb-fab-sms','/assets/phone.html#sms','\u2709\uFE0F','\uBB38\uC790',206);
mk('pb-fab-fav','','\u2B50','\uC990\uACA8\uCC3E\uAE30',264,function(){if(window.pbFav)window.pbFav();});
function set(v){
  open=v;
  scrim.style.display=v?'block':'none';
  items.forEach(function(e){e.style.display=v?'flex':'none';});
  main.style.transform=v?'rotate(45deg)':'none';
  main.setAttribute('aria-expanded',v?'true':'false');
}
main.addEventListener('click',function(){set(!open);});
scrim.addEventListener('click',function(){set(false);});
window.addEventListener('pageshow',function(){set(false);});
})();"""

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
            override fun onPageFinished(v: WebView, url: String) {
                if (!url.contains("phone.html") && !url.contains("clock.html")) v.evaluateJavascript(fab, null)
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
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() else finish() }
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
