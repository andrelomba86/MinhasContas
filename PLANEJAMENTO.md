# Minhas contas — Planejamento do aplicativo Android

## 1. Visão e escopo

Aplicativo Android nativo para controlar **dívidas e pagamentos a realizar**, com:

- dívida única ou recorrente (mensal/anual, sem data de fim);
- data de vencimento;
- antecedência de aviso configurável por dívida, com padrão global;
- opção de desativar notificações individualmente por dívida;
- notificação com ação **“Marcar pago”**, sem abrir o app;
- tela inicial com visualização em **Lista** (próximos 30 dias) e **Mensal** (calendário);
- valor da dívida atualizável, preservando o histórico de valores anteriores.

**Fora do escopo:** receitas, despesas, saldo, orçamento, categorias financeiras,
integração bancária, gráficos de gastos e controle financeiro geral. O app trata
apenas de obrigações a pagar e do histórico de quitação.

---

## 2. Stack recomendada

| Área | Escolha |
|---|---|
| Linguagem | Kotlin |
| Interface | Jetpack Compose + Material 3 |
| Persistência | Room + DataStore |
| Assíncrono | Coroutines + Flow |
| Injeção de dependência | Hilt |
| Navegação | Navigation Compose |
| Datas | `java.time` (`LocalDate`, `YearMonth`, `ZoneId`) |
| Lembretes | `AlarmManager` + `BroadcastReceiver` |
| Reconciliação | `WorkManager` |
| Build | Gradle Kotlin DSL + version catalog |
| SDK | `minSdk 26`, `targetSdk/compileSdk 36` |
| Testes | JUnit, Robolectric, Compose UI Test |

**Por que Kotlin nativo:** o requisito é Android-only e o núcleo do app depende de
APIs sensíveis do sistema — alarmes exatos, ações de notificação, reinício do
aparelho e mudança de fuso. Kotlin/Compose entrega isso com menos camadas e melhor
controle do que Flutter ou React Native.

`minSdk 26` permite usar `java.time` sem desugaring e cobre praticamente todos os
aparelhos relevantes.

---

## 3. Arquitetura

Padrão **MVVM + fluxo unidirecional de dados**, em módulo único inicialmente:

```text
UI (Compose)
  └── ViewModel (StateFlow)
        └── UseCases
              ├── Repository (Room)
              ├── SettingsRepository (DataStore)
              └── ReminderScheduler (AlarmManager)
```

Camadas:

```text
data/
  local/          Room, DAOs, entidades, conversores
  repository/     DebtRepository, OccurrenceRepository
  settings/       SettingsDataStore
domain/
  model/          Debt, Occurrence, Recurrence, Settings
  usecase/        CreateDebt, MarkPaid, UndoPayment, EnsureOccurrences
  recurrence/     RecurrenceCalculator
reminder/
  ReminderScheduler
  ReminderAlarmReceiver
  MarkPaidActionReceiver
  RescheduleReceiver (boot, fuso, hora, atualização do app)
  Notifications
ui/
  home/ form/ detail/ settings/ onboarding/
```

Injetar um `Clock` para permitir testes determinísticos de datas e horários.

---

## 4. Modelo de dados

### `Debt`

| Campo | Tipo | Observação |
|---|---|---|
| `id` | String/UUID | chave primária |
| `title` | String | nome da dívida |
| `creditor` | String? | opcional |
| `amountCents` | Long? | valor vigente em centavos; nunca `Double` |
| `recurrence` | `SINGLE`, `MONTHLY`, `YEARLY` | tipo |
| `firstDueDate` | LocalDate | primeiro vencimento |
| `leadDaysOverride` | Int? | `null` usa o padrão global |
| `notes` | String? | observações |
| `archived` | Boolean | arquivada deixa de gerar lembretes |
| `createdAt/updatedAt` | Instant | auditoria |

### `Occurrence`

Representa um vencimento concreto de uma dívida. Uma dívida recorrente gera
ocorrências ao longo do tempo, mas nunca infinitas de uma vez.

| Campo | Tipo | Observação |
|---|---|---|
| `id` | Long | também serve como ID da notificação |
| `debtId` | String | FK |
| `periodKey` | String | `"once"`, `"2026-07"` ou `"2026"` |
| `dueDate` | LocalDate | vencimento calculado |
| `amountCentsSnapshot` | Long? | congela o valor daquela ocorrência |
| `status` | `PENDING`, `PAID` | estado |
| `paidAt` | Instant? | data do pagamento |
| `notifiedAt` | Instant? | controle contra duplicidade |

Restrição: `UNIQUE(debtId, periodKey)`. Índices em `dueDate` e `status`.

### `DebtAmountHistory`

| Campo | Tipo |
|---|---|
| `id` | Long |
| `debtId` | String |
| `previousAmountCents` | Long? |
| `newAmountCents` | Long? |
| `changedAt` | Instant |

### Configurações (`DataStore`)

- `defaultLeadDays` — padrão sugerido: **3 dias**
- `notificationTime` — padrão sugerido: **09:00**
- `showAmountOnLockScreen` — padrão sugerido: **false**
- `overdueReminderEnabled` — lembrete diário de atraso; padrão **false**
- `homeViewMode` — `LIST` ou `MONTHLY`

---

## 5. Regras de negócio

### Recorrência

- **Única:** uma ocorrência, `periodKey = "once"`.
- **Mensal:** repete todo mês no dia do primeiro vencimento.
- **Anual:** repete todo ano no mês/dia do primeiro vencimento.
- **Sem data de fim:** recorrência indefinida; o usuário encerra arquivando a dívida.
- **Dia 29, 30 ou 31:** usar o último dia do mês quando o mês não tiver o dia original.
  - Exemplo: vencimento dia 31 → fevereiro vence em 28 ou 29.
- **29 de fevereiro:** em ano não bissexto, vence em 28 de fevereiro.
- **Fuso horário:** datas são locais; o horário do lembrete usa o fuso do aparelho.
  Ao mudar de fuso, recalcular os alarmes.

### Geração de ocorrências

Materializar sob demanda, sem criar datas infinitas:

1. Gerar todas as ocorrências com vencimento até hoje (incluindo atrasadas).
2. Gerar as ocorrências do horizonte de **hoje + 31 dias** (buffer para a Lista).
3. Ao marcar uma ocorrência como paga, gerar a seguinte, se necessário.
4. Meses futuros além do horizonte são apenas projetados para a visão Mensal.
5. Se o usuário pagar uma ocorrência projetada, materializá-la antes da gravação.

### Antecedência

```text
dataDoLembrete = dueDate - (leadDaysOverride ?: defaultLeadDays)
horaDoLembrete = notificationTime
```

- `leadDays = 0` significa avisar no próprio dia.
- Validar entre `0` e `365` dias.
- Se a data do lembrete já passou e a ocorrência continua pendente, notificar na
  próxima execução do agendador.
- O lembrete principal ocorre uma vez por ocorrência. Atualizar a notificação no
  dia do vencimento.
- Após o vencimento, a dívida aparece como **Atrasada** no app; o lembrete diário
  de atraso é opcional.

### Pagamento

- **“Marcar pago”** marca a ocorrência específica como `PAID` com `paidAt = agora`.
- A operação deve ser **idempotente**: se já estiver paga, apenas cancela a notificação.
- Em recorrentes, a próxima ocorrência é criada/agendada imediatamente.
- Permitir **desfazer** o pagamento no app e, se possível, na própria notificação.
- Arquivar uma dívida mantém o histórico e cancela lembretes futuros; excluir remove
  os dados com confirmação.

### Alteração de valor

1. O novo valor passa a valer **a partir de hoje**.
2. Inserir registro em `DebtAmountHistory`.
3. Atualizar `Debt.amountCents`.
4. Atualizar o snapshot das ocorrências **pendentes com vencimento hoje ou depois**.
5. Nunca alterar ocorrências já pagas.
6. Ocorrências atrasadas anteriores a hoje mantêm o valor antigo.
7. A alteração deve ocorrer em transação no Room.
8. Atualizar/cancelar notificações já exibidas para ocorrências afetadas.
9. Reajuste com data futura fica para uma fase posterior.

### Status exibido

- `Pago`
- `Hoje`
- `Vence em X dias`
- `Atrasado há X dias`

---

## 6. Notificações e agendamento

### Estratégia

Usar **um alarme para o próximo lembrete mais próximo**, em vez de um alarme por dívida:

1. O agendador consulta todas as ocorrências pendentes.
2. Calcula o próximo instante de lembrete.
3. Agenda um `AlarmManager.setExactAndAllowWhileIdle(...)`.
4. Ao disparar, o receptor emite as notificações vencidas, marca `notifiedAt` e
   agenda o próximo alarme.

Vantagens: menos consumo, menos alarmes órfãos e recomputação simples após
qualquer alteração.

### Fallback

- Android 12+ exige `SCHEDULE_EXACT_ALARM`; verificar `canScheduleExactAlarms()`.
- Sem permissão exata, usar alarme inexato e exibir aviso nas configurações.
- `WorkManager` periódico (24h) atua apenas como reconciliação/reparo, nunca como
  mecanismo principal de pontualidade.

### Reagendamento obrigatório

Registrar receptores para:

- `BOOT_COMPLETED` — alarmes não sobrevivem ao reinício.
- `TIME_SET` e `TIMEZONE_CHANGED` — mudança de horário/fuso.
- `MY_PACKAGE_REPLACED` — atualização do app.
- Alteração, criação, edição, pagamento ou arquivamento de dívida.

### Conteúdo da notificação

```text
Título: Vence em 3 dias: Empréstimo banco
Texto:  Vencimento: 10/12/2026 • R$ 250,00
Ações:  [Marcar pago]  [Abrir]
```

- Toque abre o detalhe da dívida.
- Ação **“Marcar pago”** usa `PendingIntent` explícito, imutável e receiver não exportado.
- O receptor valida a ocorrência, grava o pagamento via `goAsync()` + coroutine,
  cancela a notificação e reagenda.
- Canal de alta importância para lembretes; canal silencioso para confirmações.
- Agrupar notificações do mesmo dia.
- Opção de ocultar valor/nome em tela bloqueada.

---

## 7. Telas

### 7.1 Início — Lista (próximos 30 dias)

- Janela fixa: **hoje até hoje + 30 dias**, inclusive.
- Sem carregamento infinito e sem geração contínua de meses futuros.
- **Atrasadas:** seção separada no topo, pois não devem desaparecer da tela.
- Ordenação por vencimento dentro de cada seção.
- Pagos ficam ocultos por padrão, com opção “Mostrar pagos” para exibi-los atenuados.
- Ação “Marcar pago” disponível em cada item.
- FAB “Nova dívida”.

```text
Atrasadas (se houver)
Próximos 30 dias
  [ ] Dívida A — 12/12/2026 — R$ 200,00
  [ ] Dívida B — 20/12/2026 — R$ 150,00
```

### 7.2 Início — Mensal

- Calendário do mês com navegação e botão “Hoje”.
- Indicadores por dia: pendente, atrasado e pago.
- Pagos aparecem atenuados.
- Tocar no dia abre a lista de vencimentos e ações.
- Meses futuros usam ocorrências projetadas; registros persistidos têm prioridade.
- Swipe horizontal ou setas para trocar de mês.
- Resumo opcional do mês: quantidade de pagamentos e valor total em aberto.

### 7.3 Alternância

- Seletor no topo: `[ Lista ] [ Mensal ]`.
- A escolha é salva no `DataStore` (`homeViewMode`) e restaurada ao abrir o app.

### 7.4 Nova/Editar dívida

- Nome obrigatório.
- Valor opcional.
- Tipo: Única, Mensal, Anual.
- Data do primeiro vencimento.
- Antecedência: campo com opção “usar padrão”.
- Observações.
- Validação de data e antecedência.
- Na edição do valor, registrar histórico e aplicar a regra da seção 5.

### 7.5 Detalhe da dívida

- Dados da dívida e próximo vencimento.
- Histórico de ocorrências pagas e pendentes.
- **Histórico de valores** (alterações de valor).
- Marcar como paga, desfazer pagamento, editar, arquivar e excluir.

### 7.6 Configurações

- Antecedência padrão.
- Horário padrão do lembrete.
- Status das permissões de notificação e alarme exato.
- Ocultar valores na tela bloqueada.
- Lembrete de atraso.
- Botão “Testar notificação”.
- Exportar/importar dados (fase 2).

### 7.7 Onboarding de permissões

- Explicar por que notificações e alarmes exatos são necessários.
- Atalhos para as telas de permissão do Android.

---

## 8. Permissões Android

| Permissão | Uso |
|---|---|
| `POST_NOTIFICATIONS` | Android 13+; solicitar em runtime |
| `SCHEDULE_EXACT_ALARM` | lembretes pontuais no Android 12+ |
| `RECEIVE_BOOT_COMPLETED` | reagendar após reiniciar |
| `VIBRATE` | opcional |

Não solicitar `USE_EXACT_ALARM`, pois o Google Play restringe essa permissão a
apps cujo núcleo seja alarme/calendário. Preferir `SCHEDULE_EXACT_ALARM` com
fallback e orientação ao usuário.

---

## 9. Privacidade e segurança

- Dados **somente locais**, sem conta, sem servidor, sem anúncios e **sem permissão
  de internet**.
- Valores monetários em `Long` (centavos), formatados em BRL.
- Tela de bloqueio: opção para ocultar nome/valor da notificação.
- Definir política de backup:
  - Recomendado no MVP: desativar backup automático (`allowBackup=false`) por serem
    dados sensíveis.
  - Fase 2: exportação/importação manual em JSON via Storage Access Framework.
- Play Store: declarar “nenhum dado coletado” na seção Data Safety e publicar
  política de privacidade simples.

---

## 10. Testes

### Unitários

- Cálculo de recorrência mensal/anual.
- Dia 31 em fevereiro; 29 de fevereiro em ano não bissexto.
- Cálculo de antecedência e horário do lembrete.
- Escolha do próximo alarme.
- Pagamento idempotente e geração da próxima ocorrência.
- Virada de mês/ano e mudança de fuso.
- Janela exata de 30 dias da Lista.
- Alteração de valor preservando pagamentos e atrasados anteriores.
- Uso de `Clock` fixo.

### Instrumentados

- DAOs e migrações do Room.
- Persistência das configurações.
- Receiver de “Marcar pago”.
- Reagendamento após boot e mudança de horário.
- Testes Compose dos fluxos principais.

### Matriz manual

- Android 8, 11, 12, 13, 14, 15 e 16.
- Pixel, Samsung e Xiaomi/Redmi, por causa das restrições de bateria.
- Cenários: reinício, fuso alterado, permissão negada, notificação descartada,
  dívida atrasada e desfazer pagamento.

### Critérios de aceite do MVP

1. Criar dívida única, mensal e anual.
2. Aplicar antecedência específica ou padrão global.
3. Notificar na data calculada.
4. “Marcar pago” funciona sem abrir o app.
5. Recorrente agenda automaticamente o próximo vencimento após pagamento.
6. Lembretes sobrevivem a reinício e mudança de fuso.
7. Atrasos e pagamentos são exibidos corretamente.
8. A tela inicial alterna entre Lista e Mensal, mantendo a escolha.
9. A Lista mostra atrasadas e o período de hoje até hoje + 30 dias.
10. A visão Mensal mostra calendário, vencimentos do dia e pagos atenuados.
11. Alterar o valor atualiza os próximos vencimentos pendentes e preserva os antigos.
12. O detalhe da dívida exibe o histórico de valores.
13. Nenhum dado sai do aparelho.

---

## 11. Roadmap

| Fase | Entrega | Estimativa |
|---|---|---|
| 0. Fundação | Projeto Gradle, Compose, Hilt, Room, DataStore, navegação | 1–2 dias |
| 1. Dívidas | CRUD, formulário, lista, validações, histórico de valor | 4 dias |
| 2. Ocorrências | Recorrência, geração, pagamento, desfazer, projeções | 3 dias |
| 3. Lembretes | AlarmManager, notificações, ação “Marcar pago”, boot/fuso | 4–5 dias |
| 4. Início | Lista de 30 dias + calendário mensal + persistência da visão | 3 dias |
| 5. Configurações | Padrões, permissões, onboarding, tela bloqueada | 2 dias |
| 6. Qualidade | Testes, acessibilidade, ajustes de UX, correções | 3 dias |
| 7. Publicação | Assinatura, AAB, política de privacidade, Play Console | 2 dias |

Total aproximado: **19–23 dias úteis** em tempo integral.

---

## 12. Riscos e mitigações

| Risco | Mitigação |
|---|---|
| Fabricantes matam apps em segundo plano | Testar Samsung/Xiaomi; orientar desativar otimização de bateria; WorkManager de reconciliação |
| Alarme exato negado | Detectar permissão, usar fallback inexato e avisar o usuário |
| Notificação duplicada ou perdida | `notifiedAt`, ID único por ocorrência, reagendamento em boot/fuso/atualização |
| Regressão nas datas | Testes extensivos de fim de mês, ano bissexto e fuso |
| Escopo virar “app de finanças” | Manter somente dívidas, vencimentos e quitações |
| Projeções infinitas | Materializar apenas até hoje + 31 dias; projetar o restante sob demanda |
| Perda de histórico de valores | Snapshot por ocorrência + tabela de histórico em transação |

---

## 13. Decisões consolidadas

1. Lista mostra atrasadas + próximos 30 dias; não é fluxo contínuo/infinito.
2. Visão Mensal exibe pagos atenuados.
3. Novo valor vale a partir de hoje; pendentes de hoje em diante são atualizados.
4. Pagos e atrasados anteriores mantêm o valor da época.
5. Reajuste com data futura fica para fase posterior.
6. App local-only, sem internet, sem conta e sem servidor.

---

## 14. Status da execução

Concluído nesta primeira etapa:

- [x] Plano consolidado salvo no repositório.
- [x] Repositório git inicializado.
- [x] Projeto Android com Kotlin, Compose, Room, DataStore, Hilt e navegação.
- [x] Modelo de dívidas, ocorrências e histórico de valores.
- [x] Cálculo de recorrência mensal/anual com ajuste de fim de mês e ano bissexto.
- [x] Tela inicial com alternância Lista/Mensal e persistência da preferência.
- [x] Lista com atrasadas + próximos 30 dias e opção de mostrar pagos.
- [x] Calendário mensal com indicadores, resumo e pagos atenuados.
- [x] Cadastro de dívida única, mensal ou anual.
- [x] Detalhe com pagamento, desfazer, alteração de valor e histórico.
- [x] Configurações de antecedência padrão, horário do lembrete, privacidade e teste de notificação.
- [x] Testes unitários do cálculo de recorrência.
- [x] AlarmManager, notificações e ação "Marcar pago".
- [x] Reagendamento em boot, mudança de fuso e atualização do app.
- [x] WorkManager de reconciliação.
- [x] Estado e atalhos das permissões do Android nas configurações.
- [x] Onboarding de permissões com solicitação no primeiro uso.
- [x] Edição completa da dívida, com regeneração dos pendentes futuros ao mudar recorrência ou vencimento.
- [x] Exportação/importação manual em JSON via Storage Access Framework.
- [x] Build debug, testes e lint executados com sucesso.

Próximas etapas:

- [ ] Testes instrumentados e de interface.
- [ ] Preparação para publicação.

Build validado com:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
./gradlew :app:lintDebug
```
