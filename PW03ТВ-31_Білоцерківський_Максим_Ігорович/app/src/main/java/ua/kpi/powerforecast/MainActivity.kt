package ua.kpi.powerforecast

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ua.kpi.powerforecast.ui.AppNavigation
import ua.kpi.powerforecast.ui.theme.PowerForecastTheme

/** Створює спільні залежності один раз на весь час роботи процесу. */
class ForecastApplication : Application() {
    val container by lazy { AppContainer(this) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ForecastApplication).container
        setContent {
            PowerForecastTheme { AppNavigation(container) }
        }
    }
}
