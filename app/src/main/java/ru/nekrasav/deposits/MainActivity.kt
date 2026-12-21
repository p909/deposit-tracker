package ru.nekrasav.deposits

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import ru.nekrasav.deposits.ui.DepositsNavHost
import ru.nekrasav.deposits.ui.LocalAppContainer
import ru.nekrasav.deposits.ui.theme.DepositsTheme

class MainActivity : ComponentActivity() {
    /** Вклад, карточку которого нужно открыть (например, из уведомления). */
    private var pendingDepositId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDepositId = consumeDepositId(intent)

        val container = (application as DepositsApp).container
        // Разовая проверка сроков при запуске: напоминания по вкладам, добавленным извне.
        lifecycleScope.launch { container.rescheduleReminders() }
        // Актуальные курсы ЦБ РФ: не чаще раза в 12 часов, при ошибке остаются прежние.
        lifecycleScope.launch { runCatching { container.autoRefreshFxRates() } }

        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                DepositsTheme {
                    DepositsNavHost(
                        openDepositId = pendingDepositId,
                        onDepositOpened = { pendingDepositId = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeDepositId(intent)?.let { pendingDepositId = it }
    }

    /** Достаёт id вклада из intent и убирает его, чтобы пересоздание экрана не открывало вклад повторно. */
    private fun consumeDepositId(intent: Intent?): Long? {
        val id = intent?.getLongExtra(EXTRA_DEPOSIT_ID, -1L) ?: -1L
        intent?.removeExtra(EXTRA_DEPOSIT_ID)
        return id.takeIf { it >= 0L }
    }

    companion object {
        const val EXTRA_DEPOSIT_ID = "deposit_id"
    }
}
