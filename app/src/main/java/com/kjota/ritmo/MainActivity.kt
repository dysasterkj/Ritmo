package com.kjota.ritmo

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kjota.ritmo.ui.RitmoRoot
import com.kjota.ritmo.ui.RitmoTheme
import com.kjota.ritmo.ui.CarScreen
import com.kjota.ritmo.ui.TvRoot
import com.kjota.ritmo.ui.isTv

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        handleShare(intent)
        val tv = isTv(this)
        setContent {
            RitmoTheme {
                val car by vm.carMode.collectAsStateWithLifecycle()
                when {
                    tv -> TvRoot(vm)
                    car -> CarScreen(vm)
                    else -> RitmoRoot(vm)
                }
            }
        }
    }

    /** En TV, al salir a otra app (Netflix, etc.) la música se pausa para no interferir. */
    override fun onStop() {
        super.onStop()
        if (isTv(this) && !isChangingConfigurations) vm.pauseAudio()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    /** Desde Spotify, YouTube, etc. se puede "Compartir" una playlist directamente a Ritmo. */
    private fun handleShare(i: Intent?) {
        if (i?.getBooleanExtra("open_search", false) == true) {
            i.removeExtra("open_search")
            vm.requestSearch()
        }
        if (i?.action == "com.kjota.ritmo.PLAY") {
            val id = i.getStringExtra("sc_id")
            if (id != null) {
                vm.playFromSearch(
                    com.kjota.ritmo.data.Track(id, i.getStringExtra("sc_title") ?: "", i.getStringExtra("sc_artist") ?: "", i.getIntExtra("sc_dur", 0))
                )
            }
            i.action = null
        }
        if (i?.action == Intent.ACTION_SEND && i.type?.startsWith("text/") == true) {
            i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { vm.setPendingImport(it) }
        }
    }
}
