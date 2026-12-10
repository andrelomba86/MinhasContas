package br.com.minhascontas.ui.settings

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.minhascontas.domain.model.AppSettings
import br.com.minhascontas.util.canScheduleExactAlarms
import br.com.minhascontas.util.openExactAlarmSettings
import br.com.minhascontas.util.openNotificationSettings
import kotlinx.coroutines.flow.collect
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let(viewModel::exportData)
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) pendingImportUri = uri
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Configurações", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Lembretes",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LeadDaysCard(
                settings = settings,
                onDecrease = {
                    viewModel.setDefaultLeadDays((settings.defaultLeadDays - 1).coerceAtLeast(0))
                },
                onIncrease = {
                    viewModel.setDefaultLeadDays((settings.defaultLeadDays + 1).coerceAtMost(365))
                },
            )

            SettingRow(
                title = "Horário do lembrete",
                description = "Padrão para todas as dívidas.",
                trailing = {
                    TextButton(onClick = { showTimePicker = true }) {
                        Text(
                            text = settings.notificationTime.format(
                                DateTimeFormatter.ofPattern("HH:mm"),
                            ),
                        )
                    }
                },
            )

            SettingRow(
                title = "Testar notificação",
                description = "Envia um lembrete de exemplo para conferir som e permissão.",
                trailing = {
                    TextButton(onClick = viewModel::sendTestNotification) {
                        Text("Testar")
                    }
                },
            )

            Text(
                text = "Privacidade",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )

            SettingRow(
                title = "Mostrar valores na tela bloqueada",
                description = "Se desativado, a notificação oculta nome e valor.",
                trailing = {
                    Switch(
                        checked = settings.showAmountOnLockScreen,
                        onCheckedChange = viewModel::setShowAmountOnLockScreen,
                    )
                },
            )

            SettingRow(
                title = "Lembrete diário de atraso",
                description = "Avisar todos os dias enquanto a dívida estiver em atraso.",
                trailing = {
                    Switch(
                        checked = settings.overdueReminderEnabled,
                        onCheckedChange = viewModel::setOverdueReminderEnabled,
                    )
                },
            )

            Text(
                text = "Permissões",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )

            ReminderPermissionsCard()

            Text(
                text = "Dados",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ),
            ) {
                Text(
                    text = "Seus dados ficam somente neste aparelho. O app não usa internet, conta ou servidor.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp),
                )
            }

            SettingRow(
                title = "Exportar dados",
                description = "Salva um backup JSON com dívidas, vencimentos e histórico.",
                trailing = {
                    TextButton(
                        onClick = {
                            exportLauncher.launch("minhas-contas-backup-${LocalDate.now()}.json")
                        },
                    ) {
                        Text("Exportar")
                    }
                },
            )

            SettingRow(
                title = "Importar dados",
                description = "Substitui todos os dados atuais pelo arquivo escolhido.",
                trailing = {
                    TextButton(
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/json", "text/plain"),
                            )
                        },
                    ) {
                        Text("Importar")
                    }
                },
            )

            Text(
                text = "Minhas contas 0.1.0",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showTimePicker) {
        NotificationTimeDialog(
            initialTime = settings.notificationTime,
            onDismiss = { showTimePicker = false },
            onConfirm = { time ->
                viewModel.setNotificationTime(time)
                showTimePicker = false
            },
        )
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text("Importar backup?") },
            text = {
                Text(
                    "Todos os dados atuais serão substituídos pelo conteúdo do arquivo escolhido. Essa ação não pode ser desfeita.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportUri = null
                        viewModel.importData(uri)
                    },
                ) {
                    Text("Importar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun ReminderPermissionsCard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var exactAlarmsAllowed by remember {
        mutableStateOf(canScheduleExactAlarms(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled = NotificationManagerCompat.from(context)
                    .areNotificationsEnabled()
                exactAlarmsAllowed = canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PermissionRow(
        title = "Notificações",
        enabled = notificationsEnabled,
        onOpen = { openNotificationSettings(context) },
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PermissionRow(
            title = "Alarmes exatos",
            enabled = exactAlarmsAllowed,
            onOpen = { openExactAlarmSettings(context) },
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    enabled: Boolean,
    onOpen: () -> Unit,
) {
    SettingRow(
        title = title,
        description = if (enabled) {
            "Permissão concedida."
        } else {
            "Necessária para os lembretes funcionarem corretamente."
        },
        trailing = {
            if (enabled) {
                Text(
                    text = "Ativo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                TextButton(onClick = onOpen) {
                    Text("Permitir")
                }
            }
        },
    )
}

@Composable
private fun LeadDaysCard(
    settings: AppSettings,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Antecedência padrão",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Usada quando a dívida não define uma antecedência própria.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDecrease, enabled = settings.defaultLeadDays > 0) {
                Icon(Icons.Default.Remove, contentDescription = "Diminuir")
            }
            Text(
                text = settings.defaultLeadDays.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(34.dp),
            )
            IconButton(onClick = onIncrease, enabled = settings.defaultLeadDays < 365) {
                Icon(Icons.Default.Add, contentDescription = "Aumentar")
            }
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    description: String,
    trailing: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            trailing()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationTimeDialog(
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Horário do lembrete") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}
