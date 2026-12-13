package com.foxybook.app

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.foxybook.app.core.datastore.DataStoreManager
import com.foxybook.app.core.models.StartScreen
import com.foxybook.app.core.utils.LocaleHelper
import com.foxybook.app.features.onboarding.OnboardingLaunchMode
import com.foxybook.app.features.onboarding.resolveOnboardingLaunchMode
import com.foxybook.app.navigation.MainApp
import com.foxybook.app.ui.theme.FoxyBookAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Стартовый экран читается ДО setContent, чтобы маршрут не зависел от того,
        // успел ли DataStore отдать значение к моменту отрисовки графа навигации.
        var startRoute = StartScreen.NEW_BOOKS
        var onboardingLaunchMode = OnboardingLaunchMode.NONE

        // Применяем сохранённую локаль — Koin уже инициализирован в Application.onCreate()
        try {
            val dataStoreManager = org.koin.java.KoinJavaComponent.get<DataStoreManager>(DataStoreManager::class.java) as DataStoreManager
            // Читаем из кэша DataStore — обычно <1ms
            val dm = dataStoreManager
            startRoute = runBlocking { dm.startScreen.first() }
            val currentVersionCode = try {
                packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
            } catch (_: Exception) {
                1
            }
            val lastSeenVersionCode = runBlocking { dm.lastSeenVersionCode.first() }
            val hasExistingPrefs = runBlocking { dm.hasExistingPreferences.first() }
            onboardingLaunchMode = resolveOnboardingLaunchMode(
                lastSeenVersionCode = lastSeenVersionCode,
                currentVersionCode = currentVersionCode,
                hasExistingPreferences = hasExistingPrefs
            )
            Log.d(TAG, "startRoute = $startRoute, onboardingMode = $onboardingLaunchMode")
            lifecycleScope.launch {
                val language = withContext(Dispatchers.IO) { dm.appLanguage.first() }
                LocaleHelper.currentLanguage = language
                LocaleHelper.applyLocale(this@MainActivity, language)
            }
        } catch (_: Exception) {
            LocaleHelper.applyLocale(this, LocaleHelper.currentLanguage)
        }

        val resolvedStartRoute = startRoute
        val resolvedOnboardingMode = onboardingLaunchMode

        setContent {
            val dm = org.koin.compose.koinInject<DataStoreManager>()
            val themeMode by dm.themeMode.collectAsState(initial = "system")
            FoxyBookAppTheme(themeMode = themeMode) {
                MainApp(
                    startRoute = resolvedStartRoute,
                    onboardingLaunchMode = resolvedOnboardingMode
                )
            }
        }
    }

    companion object {
        private const val TAG = "FoxyBookMain"
    }
}
