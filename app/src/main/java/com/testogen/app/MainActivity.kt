package com.testogen.app

import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.testogen.app.data.prefs.AppPrefs
import com.testogen.app.ui.LocalUsdRate
import com.testogen.app.ui.LocalAppContainer
import com.testogen.app.ui.main.AppRoot
import com.testogen.app.ui.theme.TestoGenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Заставка с совой: сменить её тему на обычную. Запуск ради заставки не задерживается
        installSplashScreen()
        // Только светлая тема: тёмные значки системных панелей на прозрачном фоне
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Паролей в приложении нет: иначе телефон предлагает «сохранить пароль», приняв за него ключ нейросети
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        val container = (application as TestoGenApp).container
        // Только debug: качать обучающий ролик с адреса разработчика (проверка загрузки без релиза на GitHub)
        if (BuildConfig.DEBUG) intent.getStringExtra("debug_tutorial_url")?.let { container.tutorial.overrideUrl = it }
        setContent {
            val rate by container.prefs.usdRate.collectAsState(initial = AppPrefs.DEFAULT_RATE)
            CompositionLocalProvider(LocalAppContainer provides container, LocalUsdRate provides rate) {
                TestoGenTheme {
                    // Только в debug-сборке: открыть генерацию с готовой темой из adb
                    // (adb не умеет вводить кириллицу): am start ... --es debug_topic "Тема"
                    AppRoot(
                        debugTopic = if (BuildConfig.DEBUG) intent.getStringExtra("debug_topic") else null,
                        // Для проверки разработчиком (debug и benchmark): показать праздничный экран ещё раз
                        forceCelebration = BuildConfig.DEV_TOOLS && intent.getBooleanExtra("show_celebration", false),
                    )
                }
            }
        }
    }
}
