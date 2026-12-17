package com.example.tile

import android.app.Activity
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.PulseGateApplication

/**
 * Lightweight trampoline activity triggered from the Quick Settings Control Panel tile
 * only when Android VPN authorization has not yet been granted.
 */
class TilePermissionActivity : ComponentActivity() {

    private val vpnConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            PulseGateApplication.controller.connect(resetFailures = true)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent == null) {
            PulseGateApplication.controller.connect(resetFailures = true)
            finish()
        } else {
            vpnConsentLauncher.launch(prepareIntent)
        }
    }
}
