package com.yearos.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearos.android.navigation.YearOsAppShell
import com.yearos.android.ui.theme.YearOsTheme
import com.yearos.android.ui.viewmodel.YearOsViewModel
import com.yearos.android.worker.YearOsNotificationHelper

class MainActivity : FragmentActivity() {

    private val viewModel: YearOsViewModel by viewModels {
        YearOsViewModel.Factory(application as YearOsApplication)
    }

    private var pendingNotificationDestination by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        pendingNotificationDestination = intent?.getStringExtra(YearOsNotificationHelper.EXTRA_DESTINATION)

        splashScreen.setKeepOnScreenCondition {
            viewModel.uiState.value.isLoading
        }

        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            YearOsTheme(themeMode = state.themeMode) {
                if (!state.isLoading) {
                    YearOsAppShell(
                        state = state,
                        viewModel = viewModel,
                        notificationDestination = pendingNotificationDestination,
                        onConsumeNotificationDestination = { pendingNotificationDestination = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val dest = intent.getStringExtra(YearOsNotificationHelper.EXTRA_DESTINATION)
        if (!dest.isNullOrBlank()) {
            pendingNotificationDestination = dest
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDate()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.setJournalUnlocked(false)
        }
    }
}
