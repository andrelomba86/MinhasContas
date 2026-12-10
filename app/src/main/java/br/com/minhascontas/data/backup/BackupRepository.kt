package br.com.minhascontas.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import br.com.minhascontas.data.local.AppDatabase
import br.com.minhascontas.data.local.DebtAmountHistoryEntity
import br.com.minhascontas.data.local.DebtEntity
import br.com.minhascontas.data.local.OccurrenceEntity
import br.com.minhascontas.domain.model.OccurrenceStatus
import br.com.minhascontas.domain.model.Recurrence
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
) {
    private val debtDao = database.debtDao()
    private val occurrenceDao = database.occurrenceDao()
    private val historyDao = database.amountHistoryDao()

    suspend fun exportTo(uri: Uri): Int = withContext(Dispatchers.IO) {
        val debts = debtDao.getAll()
        val occurrences = occurrenceDao.getAll()
        val history = historyDao.getAll()

        val root = JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("exportedAt", Instant.now().toString())
            put(
                "debts",
                JSONArray().apply {
                    debts.forEach { put(it.toJson()) }
                },
            )
            put(
                "occurrences",
                JSONArray().apply {
                    occurrences.forEach { put(it.toJson()) }
                },
            )
            put(
                "amountHistory",
                JSONArray().apply {
                    history.forEach { put(it.toJson()) }
                },
            )
        }

        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("Não foi possível abrir o arquivo para escrita.")
        stream.bufferedWriter().use { writer ->
            writer.write(root.toString(2))
        }
        debts.size
    }

    suspend fun importFrom(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: error("Não foi possível abrir o arquivo de backup.")

        val root = runCatching { JSONObject(text) }
            .getOrElse { error("O arquivo não é um backup válido.") }
        val version = root.optInt("version", -1)
        require(version == BACKUP_VERSION) {
            "Versão de backup incompatível. Esperado: $BACKUP_VERSION."
        }

        val debts = root.optJSONArray("debts").toList { it.toDebtEntity() }
        val debtIds = debts.mapTo(mutableSetOf()) { it.id }
        require(debtIds.size == debts.size) {
            "O backup contém dívidas com identificadores duplicados."
        }

        val occurrences = root.optJSONArray("occurrences").toList { it.toOccurrenceEntity() }
        require(occurrences.map { it.id }.toSet().size == occurrences.size) {
            "O backup contém vencimentos com identificadores duplicados."
        }
        require(occurrences.all { it.debtId in debtIds }) {
            "O backup contém vencimentos sem uma dívida correspondente."
        }

        val history = root.optJSONArray("amountHistory").toList { it.toHistoryEntity() }
        require(history.all { it.debtId in debtIds }) {
            "O backup contém histórico sem uma dívida correspondente."
        }

        database.withTransaction {
            historyDao.deleteAll()
            occurrenceDao.deleteAll()
            debtDao.deleteAll()
            debtDao.insertAll(debts)
            occurrenceDao.insertAllForImport(occurrences)
            historyDao.insertAll(history)
        }
        debts.size
    }

    private fun DebtEntity.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("creditor", creditor ?: JSONObject.NULL)
        put("amountCents", amountCents ?: JSONObject.NULL)
        put("recurrence", recurrence.name)
        put("firstDueDate", firstDueDate.toString())
        put("leadDaysOverride", leadDaysOverride ?: JSONObject.NULL)
        put("notificationsEnabled", notificationsEnabled)
        put("notes", notes ?: JSONObject.NULL)
        put("archived", archived)
        put("createdAt", createdAt.toString())
        put("updatedAt", updatedAt.toString())
    }

    private fun JSONObject.toDebtEntity(): DebtEntity = DebtEntity(
        id = getString("id"),
        title = getString("title"),
        creditor = optionalString("creditor"),
        amountCents = optionalLong("amountCents"),
        recurrence = Recurrence.valueOf(getString("recurrence")),
        firstDueDate = LocalDate.parse(getString("firstDueDate")),
        leadDaysOverride = optionalInt("leadDaysOverride"),
        notificationsEnabled = optBoolean("notificationsEnabled", true),
        notes = optionalString("notes"),
        archived = optBoolean("archived", false),
        createdAt = Instant.parse(getString("createdAt")),
        updatedAt = Instant.parse(getString("updatedAt")),
    )

    private fun OccurrenceEntity.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("debtId", debtId)
        put("periodKey", periodKey)
        put("dueDate", dueDate.toString())
        put("amountCentsSnapshot", amountCentsSnapshot ?: JSONObject.NULL)
        put("status", status.name)
        put("paidAt", paidAt?.toString() ?: JSONObject.NULL)
        put("notifiedAt", notifiedAt?.toString() ?: JSONObject.NULL)
    }

    private fun JSONObject.toOccurrenceEntity(): OccurrenceEntity = OccurrenceEntity(
        id = getLong("id"),
        debtId = getString("debtId"),
        periodKey = getString("periodKey"),
        dueDate = LocalDate.parse(getString("dueDate")),
        amountCentsSnapshot = optionalLong("amountCentsSnapshot"),
        status = OccurrenceStatus.valueOf(getString("status")),
        paidAt = optionalInstant("paidAt"),
        notifiedAt = optionalInstant("notifiedAt"),
    )

    private fun DebtAmountHistoryEntity.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("debtId", debtId)
        put("previousAmountCents", previousAmountCents ?: JSONObject.NULL)
        put("newAmountCents", newAmountCents ?: JSONObject.NULL)
        put("changedAt", changedAt.toString())
    }

    private fun JSONObject.toHistoryEntity(): DebtAmountHistoryEntity = DebtAmountHistoryEntity(
        id = getLong("id"),
        debtId = getString("debtId"),
        previousAmountCents = optionalLong("previousAmountCents"),
        newAmountCents = optionalLong("newAmountCents"),
        changedAt = Instant.parse(getString("changedAt")),
    )

    private fun JSONObject.optionalString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optionalLong(key: String): Long? =
        if (isNull(key)) null else getLong(key)

    private fun JSONObject.optionalInt(key: String): Int? =
        if (isNull(key)) null else getInt(key)

    private fun JSONObject.optionalInstant(key: String): Instant? =
        if (isNull(key)) null else Instant.parse(getString(key))

    private fun <T> JSONArray?.toList(transform: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                add(transform(getJSONObject(index)))
            }
        }
    }

    private companion object {
        const val BACKUP_VERSION = 1
    }
}
