package br.com.minhascontas.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.DebtAmountChange
import br.com.minhascontas.domain.model.DueStatus
import br.com.minhascontas.domain.model.Occurrence
import br.com.minhascontas.domain.model.OccurrenceStatus
import br.com.minhascontas.ui.components.SectionHeader
import br.com.minhascontas.ui.components.StatusBadge
import br.com.minhascontas.util.formatCents
import br.com.minhascontas.util.formatDate
import br.com.minhascontas.util.formatDateTime
import br.com.minhascontas.util.parseAmountToCents
import br.com.minhascontas.util.recurrenceDescription
import br.com.minhascontas.util.recurrenceLabel
import java.math.BigDecimal
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtDetailScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    viewModel: DebtDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAmountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { onBack() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detalhes", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Editar dívida",
                        )
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Excluir dívida",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                }
            }
            state.debt == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Dívida não encontrada.")
                }
            }
            else -> {
                val debt = state.debt!!
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        DebtCard(
                            debt = debt,
                            onChangeAmount = { showAmountDialog = true },
                            onArchive = viewModel::archive,
                        )
                    }
                    item {
                        SectionHeader(
                            title = "Histórico de valores",
                            count = state.amountHistory.size,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    if (state.amountHistory.isEmpty()) {
                        item {
                            Text(
                                text = "Nenhuma alteração de valor registrada.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(state.amountHistory, key = { it.id }) { change ->
                            AmountHistoryRow(change)
                        }
                    }
                    item {
                        SectionHeader(
                            title = "Vencimentos",
                            count = state.occurrences.size,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    if (state.occurrences.isEmpty()) {
                        item {
                            Text(
                                text = "Nenhum vencimento gerado.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(state.occurrences, key = { it.id }) { occurrence ->
                            OccurrenceRow(
                                occurrence = occurrence,
                                onMarkPaid = { viewModel.markPaid(occurrence.id) },
                                onUndo = { viewModel.undoPayment(occurrence.id) },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (showAmountDialog && state.debt != null) {
        ChangeAmountDialog(
            debt = state.debt!!,
            onDismiss = { showAmountDialog = false },
            onConfirm = { amount ->
                viewModel.changeAmount(amount)
                showAmountDialog = false
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Excluir dívida?") },
            text = {
                Text("Todos os vencimentos e o histórico desta dívida serão removidos permanentemente.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun DebtCard(
    debt: Debt,
    onChangeAmount: () -> Unit,
    onArchive: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = debt.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            debt.creditor?.let { creditor ->
                Text(
                    text = creditor,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = formatCents(debt.amountCents),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${recurrenceLabel(debt.recurrence)} · ${recurrenceDescription(debt.recurrence, debt.firstDueDate)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = if (!debt.notificationsEnabled) {
                    "Notificações desativadas"
                } else {
                    debt.leadDaysOverride?.let { "Aviso: $it dias antes" }
                        ?: "Aviso: antecedência padrão"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            debt.notes?.let { notes ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onChangeAmount) {
                    Text("Alterar valor")
                }
                TextButton(onClick = onArchive) {
                    Text("Arquivar")
                }
            }
        }
    }
}

@Composable
private fun AmountHistoryRow(change: DebtAmountChange) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "${formatCents(change.previousAmountCents)} → ${formatCents(change.newAmountCents)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = formatDateTime(change.changedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OccurrenceRow(
    occurrence: Occurrence,
    onMarkPaid: () -> Unit,
    onUndo: () -> Unit,
) {
    val today = LocalDate.now()
    val status = when {
        occurrence.status == OccurrenceStatus.PAID -> DueStatus.PAID
        occurrence.dueDate.isBefore(today) -> DueStatus.OVERDUE
        else -> DueStatus.PENDING
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = formatDate(occurrence.dueDate),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = formatCents(occurrence.amountCentsSnapshot),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge(status)
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (status == DueStatus.PAID) {
                    TextButton(onClick = onUndo) { Text("Desfazer pagamento") }
                } else {
                    TextButton(onClick = onMarkPaid) { Text("Marcar pago") }
                }
            }
        }
    }
}

@Composable
private fun ChangeAmountDialog(
    debt: Debt,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit,
) {
    val initial = debt.amountCents
        ?.let { BigDecimal(it).movePointLeft(2).toPlainString() }
        .orEmpty()
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alterar valor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "O novo valor vale a partir de hoje. Pagamentos antigos e vencimentos anteriores a hoje serão preservados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    label = { Text("Novo valor") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (text.isBlank()) {
                        onConfirm(null)
                    } else {
                        val cents = parseAmountToCents(text)
                        if (cents == null) {
                            error = "Valor inválido."
                        } else {
                            onConfirm(cents)
                        }
                    }
                },
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}
