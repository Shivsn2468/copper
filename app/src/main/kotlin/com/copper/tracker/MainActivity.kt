package com.copper.tracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.copper.core.designsystem.CopperTheme
import com.copper.core.feature.AppLinks
import com.copper.core.feature.DailyChecks
import com.copper.core.feature.SharedRoutes
import com.copper.core.feature.hasAccess
import com.copper.core.security.AppLockController
import com.copper.core.security.LockState
import com.copper.core.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var appLock: AppLockController

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var dailyChecks: DailyChecks

    /** Set when the widget's quick-add sheet opened Copper ("More"); cleared once the add screen is open. */
    private var newEntry by mutableStateOf<NewEntryRequest?>(null)

    /** Set when a notification asked for one of [AppLinks.SCREENS]; cleared once that screen is open. */
    private var screen by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation the add screen is already open; only a fresh start reads the request.
        if (savedInstanceState == null) {
            newEntry = intent.newEntryRequest()
            screen = intent.screenRequest()
        }
        enableEdgeToEdge()
        setContent {
            CopperTheme {
                val lockState by appLock.state.collectAsStateWithLifecycle()
                val covered = lockState != LockState.UNLOCKED
                Box(Modifier.fillMaxSize()) {
                    // The app stays underneath so you return to the same screen after unlocking.
                    // While covered, it is hidden from TalkBack too.
                    CopperApp(
                        features = featureRegistry,
                        modifier = if (covered) Modifier.clearAndSetSemantics { } else Modifier,
                        newEntry = newEntry,
                        onNewEntryOpened = { newEntry = null },
                        screen = screen,
                        onScreenOpened = { screen = null },
                    )
                    when (lockState) {
                        LockState.LOADING -> Surface(Modifier.fillMaxSize()) {}
                        LockState.LOCKED -> LockScreen(appLock)
                        LockState.UNLOCKED -> Unit
                    }
                }
            }
        }
    }

    /** Copper was already open when "More" was tapped in the quick-add sheet, or a notification was. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.newEntryRequest()?.let { newEntry = it }
        intent.screenRequest()?.let { screen = it }
    }

    private fun Intent.screenRequest(): String? = getStringExtra(AppLinks.EXTRA_SCREEN)?.takeIf { it in AppLinks.SCREENS }

    private fun Intent.newEntryRequest(): NewEntryRequest? {
        if (!getBooleanExtra(AppLinks.EXTRA_NEW_ENTRY, false)) return null
        val account = getLongExtra(AppLinks.EXTRA_ACCOUNT_ID, SharedRoutes.NONE)
        if (account == SharedRoutes.NONE) return null
        val category = getLongExtra(AppLinks.EXTRA_CATEGORY_ID, SharedRoutes.NONE).takeIf { it != SharedRoutes.NONE }
        val amount = getLongExtra(AppLinks.EXTRA_AMOUNT_PAISE, SharedRoutes.NONE).takeIf { it > 0 }
        return NewEntryRequest(
            accountId = account,
            categoryId = category,
            amountPaise = amount,
            received = getBooleanExtra(AppLinks.EXTRA_RECEIVED, false),
            note = getStringExtra(AppLinks.EXTRA_NOTE)?.take(200),
        )
    }

    // onStart runs before Copper is drawn again, so a lock is in place before any data shows.
    override fun onStart() {
        super.onStart()
        appLock.movedToForeground()
        tellFeaturesAppOpened()
    }

    /** Lets switched-on features catch up (e.g. bank SMS missed while Copper wasn't running). */
    private fun tellFeaturesAppOpened() {
        lifecycleScope.launch {
            val off = settings.switchedOffFeatures.first()
            featureRegistry
                .filter { it.id !in off }
                .filter { it.hasAccess(this@MainActivity) }
                .forEach { it.onAppOpened(applicationContext) }
            // Android may have dropped the daily job, e.g. after a force stop or a refused permission.
            dailyChecks.refresh()
        }
    }

    override fun onStop() {
        super.onStop()
        // Turning the phone sideways stops and restarts the window; that is not leaving the app.
        if (!isChangingConfigurations) appLock.movedToBackground()
    }
}
