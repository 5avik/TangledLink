package com.v2ray.ang.ui

import android.app.Application
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.v2ray.ang.ui.base.BaseComponentActivity
import com.v2ray.ang.ui.compose.MintLogo
import com.v2ray.ang.ui.compose.mintGrid
import com.v2ray.ang.ui.compose.sceneMotionAllowed
import com.v2ray.ang.ui.main.MainActivity
import com.v2ray.ang.ui.main.mintAnimations
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class SplashViewModel(application: Application) : AndroidViewModel(application) {
    suspend fun motionEnabled() = withTimeoutOrNull(350L) {
        getApplication<Application>().mintAnimations().first()
    } ?: false
}

class SplashActivity : BaseComponentActivity() {
    @Composable
    override fun ScreenContent() {
        val model: SplashViewModel = viewModel()
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val allowed = sceneMotionAllowed()
        val progress = remember { Animatable(0f) }
        val enabled by produceState<Boolean?>(null, model) { value = model.motionEnabled() }
        LaunchedEffect(lifecycle, enabled, allowed) {
            if (lifecycle != Lifecycle.State.RESUMED || enabled == null || isFinishing) return@LaunchedEffect
            if (enabled == true && allowed) {
                progress.animateTo(1f, tween(620, easing = LinearEasing))
            }
            if (!isFinishing) {
                startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                finish()
                overridePendingTransition(0, 0)
            }
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).mintGrid()
            .safeDrawingPadding().padding(32.dp), contentAlignment = Alignment.Center) {
            MintLogo(Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(5f)) {
                if (enabled == false || (enabled == true && !allowed)) 1f else progress.value
            }
        }
    }
}
