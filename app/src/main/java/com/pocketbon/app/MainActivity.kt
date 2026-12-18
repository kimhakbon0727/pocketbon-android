package com.pocketbon.app

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebViewAssetLoader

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
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val fab = """(function(){if(document.getElementById('pb-fab'))return;function mk(id,href,t,b){var a=document.createElement('a');a.id=id;a.href=href;a.textContent=t;a.style.cssText='position:fixed;right:16px;bottom:'+b+'px;z-index:99999;width:52px;height:52px;border-radius:50%;background:#7c6fff;color:#fff;font-size:24px;display:flex;align-items:center;justify-content:center;text-decoration:none;box-shadow:0 4px 12px rgba(0,0,0,.4)';document.body.appendChild(a);}mk('pb-fab','/assets/phone.html','\uD83D\uDCDE',24);mk('pb-fab2','/assets/clock.html','\u23F0',88);})();"""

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
