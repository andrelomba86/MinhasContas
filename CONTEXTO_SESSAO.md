# Contexto da sessão — Minhas contas

Atualizado em: 2026-12-10

## Objetivo

Aplicativo Android local-first para controlar dívidas, vencimentos recorrentes e lembretes de pagamento.

## Estado atual

- Nome exibido: **Minhas contas**
- `applicationId`: `br.com.minhascontas`
- `namespace` e pacotes Kotlin internos: `br.com.minhascontas`
- Banco Room: `minhas_contas.db`
- Versão: `0.1.0` (`versionCode 1`)
- `minSdk 26`, `targetSdk/compileSdk 36`
- APK: `app/build/outputs/apk/debug/app-debug.apk`
- Sem emulador/dispositivo disponível; APK ainda não foi executado manualmente.
- Room schema versão 2, com migração `1 -> 2` para notificações por dívida.

## Stack

Kotlin, Jetpack Compose/Material 3, Room, DataStore, Hilt, Navigation Compose, AlarmManager e WorkManager.

Versões principais:

- AGP `8.13.2`
- Gradle `8.14.3`
- Kotlin `2.2.21`
- KSP `2.2.21-2.0.5`
- Hilt `2.57.2`
- Compose BOM `2025.10.01`
- Room `2.7.2`
- DataStore `1.1.7`
- WorkManager `2.10.5`
- Navigation `2.9.3`
- Lifecycle `2.9.3`
- Activity Compose `1.10.1`
- AndroidX Hilt `1.2.0`

## Funcionalidades implementadas

- Cadastro, edição e exclusão de dívidas.
- Recorrência única, semanal, mensal e anual.
- Visualização em Lista com atrasadas e próximos 30 dias.
- Visualização Mensal com resumo e navegação entre meses.
- Calendário mensal oculto por padrão, com botão **Mostrar/Ocultar calendário**.
- Navegação de mês com botões anterior/próximo e **Hoje**.
- Ação **Marcar pago** na lista, detalhe, notificação e onboarding.
- Desfazer pagamento.
- Histórico de alterações de valor.
- Lembretes com AlarmManager, notificação e ação sem abrir o app.
- Opção individual por dívida para desativar notificações.
- Reagendamento após boot, mudança de horário/fuso e atualização do app.
- WorkManager para reconciliação periódica dos lembretes.
- Onboarding com solicitação de permissões de notificação e alarme exato.
- Exportação/importação de backup JSON via Storage Access Framework.
- Ícone adaptativo, redondo e monocromático.
- Ajuste visual dos cards pagos para remover borda/sombra cinza.

## Decisões importantes

- Dados ficam somente no aparelho; sem conta, internet ou servidor.
- `allowBackup=false`.
- Lista mostra atrasadas + janela de 30 dias.
- Horizonte de ocorrências: `OCCURRENCE_HORIZON_DAYS = 397L`.
- Um alarme global; `setExactAndAllowWhileIdle` com fallback para `setAndAllowWhileIdle`.
- Canais de notificação: `due_reminders` e `payment_confirmations`.
- Notificações são ativadas por padrão em cada dívida e podem ser desligadas no formulário.
- Dívidas sem notificação são ignoradas no agendamento e no envio; notificações existentes são canceladas ao desativar.
- Ação de pagamento usa `PendingIntent` explícito, imutável e receiver não exportado.
- Alteração de recorrência/vencimento apaga pendentes a partir de hoje e regenera; preserva pagos e passados.
- Alteração de valor atualiza pendentes futuros e grava histórico.
- Onboarding usa flag no DataStore.
- Backup JSON versão `1` com `org.json`; importação substitui dívidas, ocorrências e histórico. Configurações não são exportadas. Backups antigos sem o campo de notificações importam com lembretes ativados.
- Room usa migração `1 -> 2` adicionando `notificationsEnabled INTEGER NOT NULL DEFAULT 1`.
- Ao ocultar o calendário, o dia selecionado é limpo.
- Cards pagos usam cor sólida resultante de `lerp(surface, surfaceVariant, 0.45f)` e elevação `0.dp`.
- O applicationId, o namespace/pacotes Kotlin e o banco foram renomeados; instalações antigas não compartilham dados.
- Classes internas principais também foram renomeadas: `MinhasContasApplication`, `MinhasContasNavHost` e `MinhasContasTheme`.

## Validação

Comando usado:

```bash
JAVA_HOME=/tmp/opencode/jdk-21 \
ANDROID_HOME=/tmp/opencode/android-sdk \
ANDROID_SDK_ROOT=/tmp/opencode/android-sdk \
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain
```

Resultado:

- Build debug: sucesso.
- Testes unitários: 9 testes, 0 falhas.
- Lint: 0 erros, 32 avisos.
- Warnings conhecidos: ícones Material depreciados e alvo de anotação Kotlin.

## Git

- Repositório remoto: `https://github.com/andrelomba86/MinhasContas.git`
- Branch: `main`
- Estado incluído nesta rodada: notificação por dívida, migração Room 2, renomeação de namespace/pacotes e atualização deste contexto.
- Commit anterior: `16e440c feat: conclui notificações, onboarding, edição e backup`.
- O `origin` está configurado com a URL HTTPS; o push é autenticado via SSH.
- Possíveis pushes futuros por HTTPS podem exigir credenciais/token.

## Pendências

- Testes instrumentados de Room/DataStore/receivers.
- Testes de interface Compose para os fluxos principais.
- QA manual em aparelho/emulador: permissões negadas, reboot, fuso, bateria, notificações e backup.
- Preparação de publicação: assinatura release, AAB, política de privacidade, Data Safety, ficha da Play Store e versionamento.
- Refinos opcionais: agrupar notificações do mesmo dia e orientar sobre otimização de bateria.

## Arquivos relevantes

- `PLANEJAMENTO.md`: plano geral do aplicativo.
- `app/build.gradle.kts`: applicationId, SDKs e versão.
- `app/src/main/AndroidManifest.xml`: permissões, receivers e ícone.
- `app/src/main/java/br/com/minhascontas/data/`: Room, repositórios, settings e backup.
- `app/src/main/java/br/com/minhascontas/reminder/`: agendamento, notificações e receivers.
- `app/src/main/java/br/com/minhascontas/ui/onboarding/`: primeiro uso e permissões.
- `app/src/main/java/br/com/minhascontas/ui/home/`: Lista, Mensal e calendário.
- `app/src/main/java/br/com/minhascontas/ui/form/`: cadastro/edição de dívidas.
- `app/src/main/java/br/com/minhascontas/ui/detail/`: detalhe e pagamentos.
- `app/src/main/java/br/com/minhascontas/ui/settings/`: permissões, teste e backup.
- `app/src/main/res/mipmap-anydpi-v26/` e `v33/`: ícone adaptativo.
- `artwork/app_icon.svg` e `artwork/app_icon_512.png`: fonte e PNG para loja.
