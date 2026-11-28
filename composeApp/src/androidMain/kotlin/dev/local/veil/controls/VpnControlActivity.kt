package dev.local.veil.controls

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import dev.local.veil.R
import dev.local.veil.platform.VeilVpnService

/** Runs the home-screen toggle or asks for VPN consent on behalf of the tile. */
class VpnControlActivity : ComponentActivity() {
    private var waitingForConsent = false

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        waitingForConsent = false
        if (it.resultCode == Activity.RESULT_OK && !VeilVpnService.status.value.isConnected) {
            toggleAndFinish()
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        waitingForConsent = savedInstanceState?.getBoolean("waitingForConsent") == true
    }

    override fun onResume() {
        super.onResume()
        if (waitingForConsent || isFinishing) return
        val status = VeilVpnService.status.value
        val request = if (status.isConnected || status.isBusy) null else VpnService.prepare(this)
        if (request == null) {
            toggleAndFinish()
        } else {
            waitingForConsent = true
            consent.launch(request)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("waitingForConsent", waitingForConsent)
        super.onSaveInstanceState(outState)
    }

    private fun toggleAndFinish() {
        try {
            VeilVpnService.toggleFromControl(this)
        } catch (_: IllegalStateException) {
            Toast.makeText(this, R.string.vpn_controls_error, Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, VpnControlActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun pendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
