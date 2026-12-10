package br.com.minhascontas

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import br.com.minhascontas.reminder.ReminderNotifier
import br.com.minhascontas.reminder.ReminderScheduler
import br.com.minhascontas.ui.navigation.MinhasContasNavHost
import br.com.minhascontas.ui.onboarding.OnboardingLoadingScreen
import br.com.minhascontas.ui.onboarding.OnboardingScreen
import br.com.minhascontas.ui.onboarding.OnboardingViewModel
import br.com.minhascontas.ui.theme.MinhasContasTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var scheduler: ReminderScheduler

    private val onboardingViewModel: OnboardingViewModel by viewModels()
    private val openedDebtId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            MinhasContasTheme {
                val onboardingCompleted by onboardingViewModel.completed
                    .collectAsStateWithLifecycle()
                when (onboardingCompleted) {
                    null -> OnboardingLoadingScreen()
                    false -> OnboardingScreen(onFinish = onboardingViewModel::complete)
                    true -> MinhasContasNavHost(
                        initialDebtId = openedDebtId.value,
                        onInitialDebtConsumed = { openedDebtId.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        reconcileReminders()
    }

    private fun handleIntent(intent: Intent?) {
        val debtId = intent?.getStringExtra(ReminderNotifier.EXTRA_DEBT_ID)
        if (!debtId.isNullOrBlank()) {
            openedDebtId.value = debtId
        }
    }

    private fun reconcileReminders() {
        lifecycleScope.launch {
            runCatching { scheduler.reconcile() }
        }
    }
}
