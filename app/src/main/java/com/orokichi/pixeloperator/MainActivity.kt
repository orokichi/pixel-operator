@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator

import com.orokichi.pixeloperator.ui.theme.AppMotion
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orokichi.pixeloperator.ui.Device
import com.orokichi.pixeloperator.ui.main.MainShell
import com.orokichi.pixeloperator.ui.onboarding.OnboardingFlow
import com.orokichi.pixeloperator.ui.theme.PixelOperatorTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as PixelOperatorApp
        setContent {
            PixelOperatorTheme {
                val settings by app.settings.flow.collectAsStateWithLifecycle(initialValue = null)
                val scope = rememberCoroutineScope()
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    val screen = when {
                        settings == null -> 0
                        settings?.onboarded != true || !Device.isPixel -> 1
                        else -> 2
                    }
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            (fadeIn(AppMotion.slowEffectsSpec()) +
                                scaleIn(AppMotion.slowSpatialSpec(), initialScale = 0.92f)) togetherWith
                                fadeOut(AppMotion.fastEffectsSpec())
                        },
                        label = "root",
                    ) { s ->
                        when (s) {
                            0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                ContainedLoadingIndicator(Modifier.size(96.dp))
                            }
                            1 -> OnboardingFlow(onFinished = {
                                scope.launch { app.settings.update { it.copy(onboarded = true) } }
                            })
                            else -> MainShell(onRestartSetup = {
                                scope.launch { app.settings.update { it.copy(onboarded = false) } }
                            })
                        }
                    }
                }
            }
        }
    }
}
