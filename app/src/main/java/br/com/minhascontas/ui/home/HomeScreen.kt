package br.com.minhascontas.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.minhascontas.domain.model.DueItem
import br.com.minhascontas.domain.model.DueStatus
import br.com.minhascontas.domain.model.HomeViewMode
import br.com.minhascontas.ui.components.DueItemCard
import br.com.minhascontas.ui.components.EmptyState
import br.com.minhascontas.ui.components.SectionHeader
import br.com.minhascontas.util.formatCents
import br.com.minhascontas.util.formatDate
import br.com.minhascontas.util.formatMonth
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddDebt: () -> Unit,
    onOpenDebt: (String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Minhas contas", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Controle de dívidas",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Configurações")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddDebt,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nova dívida") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            ViewModeSelector(
                selected = state.viewMode,
                onSelect = viewModel::setViewMode,
            )
            when (state.viewMode) {
                HomeViewMode.LIST -> ListContent(
                    state = state,
                    onOpenDebt = onOpenDebt,
                    onMarkPaid = viewModel::markPaid,
                    onUndo = viewModel::undoPayment,
                    onShowPaidChange = viewModel::setShowPaid,
                )
                HomeViewMode.MONTHLY -> MonthlyContent(
                    state = state,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onToday = viewModel::goToToday,
                    onSelectDay = viewModel::selectDay,
                    onClearDay = viewModel::clearSelectedDay,
                    onOpenDebt = onOpenDebt,
                    onMarkPaid = viewModel::markPaid,
                    onUndo = viewModel::undoPayment,
                )
            }
        }
    }
}

@Composable
private fun ViewModeSelector(
    selected: HomeViewMode,
    onSelect: (HomeViewMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == HomeViewMode.LIST,
            onClick = { onSelect(HomeViewMode.LIST) },
            label = { Text("Lista") },
            leadingIcon = {
                Icon(
                    Icons.Default.ViewList,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        FilterChip(
            selected = selected == HomeViewMode.MONTHLY,
            onClick = { onSelect(HomeViewMode.MONTHLY) },
            label = { Text("Mensal") },
            leadingIcon = {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
    }
}

@Composable
private fun ListContent(
    state: HomeUiState,
    onOpenDebt: (String) -> Unit,
    onMarkPaid: (DueItem) -> Unit,
    onUndo: (DueItem) -> Unit,
    onShowPaidChange: (Boolean) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Próximos 30 dias",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${formatDate(state.today)} a ${formatDate(state.today.plusDays(30))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Mostrar pagos",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = state.showPaid,
                        onCheckedChange = onShowPaidChange,
                    )
                }
            }
        }

        if (state.overdueItems.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Atrasadas",
                    count = state.overdueItems.size,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(
                items = state.overdueItems,
                key = { "overdue-${it.debtId}-${it.periodKey}" },
            ) { item ->
                DueItemCard(
                    item = item,
                    today = state.today,
                    onClick = { onOpenDebt(item.debtId) },
                    onMarkPaid = { onMarkPaid(item) },
                    onUndo = { onUndo(item) },
                )
            }
        }

        item {
            SectionHeader(
                title = "Vencimentos",
                count = state.next30DaysItems.size,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (state.overdueItems.isEmpty() && state.next30DaysItems.isEmpty()) {
            item {
                EmptyState(
                    title = "Nenhum pagamento próximo",
                    description = "Adicione uma dívida para começar a controlar os vencimentos.",
                )
            }
        } else {
            items(
                items = state.next30DaysItems,
                key = { "next-${it.debtId}-${it.periodKey}" },
            ) { item ->
                DueItemCard(
                    item = item,
                    today = state.today,
                    onClick = { onOpenDebt(item.debtId) },
                    onMarkPaid = { onMarkPaid(item) },
                    onUndo = { onUndo(item) },
                )
            }
            if (state.next30DaysItems.isEmpty()) {
                item {
                    EmptyState(
                        title = "Nada nos próximos 30 dias",
                        description = "Os próximos vencimentos aparecerão aqui.",
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyContent(
    state: HomeUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onClearDay: () -> Unit,
    onOpenDebt: (String) -> Unit,
    onMarkPaid: (DueItem) -> Unit,
    onUndo: (DueItem) -> Unit,
) {
    var calendarVisible by rememberSaveable { mutableStateOf(false) }
    val visibleItems = if (state.selectedDay != null) state.selectedDayItems else state.monthItems
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            MonthHeader(
                month = state.month,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onToday = onToday,
            )
        }
        item {
            CalendarToggleButton(
                expanded = calendarVisible,
                onClick = {
                    calendarVisible = !calendarVisible
                    if (!calendarVisible) onClearDay()
                },
            )
        }
        if (calendarVisible) {
            item {
                CalendarCard(
                    month = state.month,
                    today = state.today,
                    selectedDay = state.selectedDay,
                    items = state.monthItems,
                    onSelectDay = onSelectDay,
                )
            }
        }
        item {
            MonthSummaryCard(
                count = state.monthPendingCount,
                totalCents = state.monthPendingTotalCents,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeader(
                        title = state.selectedDay?.let { "Dia ${it.dayOfMonth}" }
                            ?: "Vencimentos do mês",
                        count = visibleItems.size,
                    )
                }
                if (state.selectedDay != null) {
                    TextButton(onClick = { onSelectDay(state.selectedDay) }) {
                        Text("Ver mês")
                    }
                }
            }
        }
        if (visibleItems.isEmpty()) {
            item {
                EmptyState(
                    title = "Nenhum vencimento",
                    description = "Não há pagamentos para este período.",
                )
            }
        } else {
            items(
                items = visibleItems,
                key = { item ->
                    item.occurrenceId?.let { "occ-$it" }
                        ?: "projected-${item.debtId}-${item.periodKey}"
                },
            ) { item ->
                DueItemCard(
                    item = item,
                    today = state.today,
                    onClick = { onOpenDebt(item.debtId) },
                    onMarkPaid = { onMarkPaid(item) },
                    onUndo = { onUndo(item) },
                )
            }
        }
    }
}

@Composable
private fun MonthHeader(
    month: YearMonth,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPreviousMonth) {
            Icon(Icons.Default.ChevronLeft, contentDescription = "Mês anterior")
        }
        Text(
            text = formatMonth(month),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onToday) {
            Text("Hoje")
        }
        IconButton(onClick = onNextMonth) {
            Icon(Icons.Default.ChevronRight, contentDescription = "Próximo mês")
        }
    }
}

@Composable
private fun CalendarToggleButton(
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onClick) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (expanded) "Ocultar calendário" else "Mostrar calendário")
        }
    }
}

@Composable
private fun CalendarCard(
    month: YearMonth,
    today: LocalDate,
    selectedDay: LocalDate?,
    items: List<DueItem>,
    onSelectDay: (LocalDate) -> Unit,
) {
    val itemsByDay = items.groupBy { it.dueDate }
    val firstDay = month.atDay(1)
    val offset = firstDay.dayOfWeek.value % 7
    val cells = buildList<LocalDate?> {
        repeat(offset) { add(null) }
        for (day in 1..month.lengthOfMonth()) add(month.atDay(day))
    }
    val rows = cells.chunked(7)
    val weekdays = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            rows.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (index in 0..6) {
                        val date = row.getOrNull(index)
                        DayCell(
                            date = date,
                            today = today,
                            selectedDay = selectedDay,
                            items = date?.let { itemsByDay[it] }.orEmpty(),
                            onClick = { date?.let(onSelectDay) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate?,
    today: LocalDate,
    selectedDay: LocalDate?,
    items: List<DueItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (date == null) {
        Box(modifier = modifier.height(46.dp))
        return
    }

    val isToday = date == today
    val isSelected = date == selectedDay
    val hasOverdue = items.any { it.status == DueStatus.OVERDUE }
    val hasPending = items.any { it.status == DueStatus.PENDING }
    val hasPaid = items.any { it.status == DueStatus.PAID }
    val description = buildString {
        append("Dia ${date.dayOfMonth}")
        if (items.isNotEmpty()) append(", ${items.size} vencimento(s)")
    }

    Box(
        modifier = modifier
            .height(46.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(9.dp))
            .then(
                when {
                    isSelected -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    else -> Modifier
                },
            )
            .then(
                when {
                    isToday -> Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(9.dp),
                    )
                    else -> Modifier
                },
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    isToday -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            if (items.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (hasOverdue) Dot(MaterialTheme.colorScheme.error)
                    if (hasPending) Dot(MaterialTheme.colorScheme.primary)
                    if (hasPaid) Dot(MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .size(4.dp)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun MonthSummaryCard(count: Int, totalCents: Long) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Em aberto no mês",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = if (count == 1) "1 pagamento" else "$count pagamentos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Total previsto",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = formatCents(totalCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}
