package com.pocketbon.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/** 시스템/다른 앱의 tel:, sms: 요청을 받아 PocketBon 전화·문자 화면으로 넘김 */
class RouterActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d = intent.data
        val n = d?.schemeSpecificPart?.substringBefore('?') ?: ""
        val isSms = intent.action == Intent.ACTION_SEND || d?.scheme in listOf("sms", "smsto", "mms", "mmsto")
        val page = "assets/phone.html#" + (if (isSms) "sms/" else "dial/") + Uri.encode(n)
        startActivity(Intent(this, MainActivity::class.java).putExtra("page", page)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
