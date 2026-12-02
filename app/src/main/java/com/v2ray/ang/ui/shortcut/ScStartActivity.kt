package com.v2ray.ang.ui.shortcut

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.v2ray.ang.ui.main.MainActivity
import java.util.UUID

/** Private entry point invoked by the launcher through Android's shortcut service. */
class ScStartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val token = UUID.randomUUID().toString()
            pendingToken = token
            startActivity(Intent(this, MainActivity::class.java).putExtra(EXTRA_START_TOKEN, token))
        }
        finish()
    }

    companion object {
        private const val EXTRA_START_TOKEN = "com.v2ray.ang.extra.SHORTCUT_START_TOKEN"
        private var pendingToken: String? = null

        // MainActivity is exported for links. Only the private shortcut can issue a start request.
        internal fun consumeStartRequest(intent: Intent): Boolean {
            val token = intent.getStringExtra(EXTRA_START_TOKEN) ?: return false
            if (pendingToken != token) return false
            pendingToken = null
            return true
        }
    }
}
