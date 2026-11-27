package com.example.smartfridge

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.smartfridge.ui.AppRoot
import com.example.smartfridge.ui.theme.FreshTheme
import com.example.smartfridge.work.Notifier
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** 點通知進來時要打開的食材 */
    private val openFood = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            val p by repo.prefs.state.collectAsState()
            FreshTheme(senior = p.senior) { AppRoot(openFood) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        i?.getLongExtra(Notifier.EXTRA_FOOD_ID, 0L)?.takeIf { it > 0 }?.let { openFood.value = it }
    }
}
