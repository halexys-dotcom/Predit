package pt.haconnect.predit.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Ficheiro de preferências dos avisos de turno.
 *
 * Um ficheiro só para isto, como o [CodigosAusenciaStore]: ligar ou desligar os avisos é uma
 * preferência do utilizador, não um dado do domínio — o esquema Room não muda por causa de um
 * interruptor.
 *
 * A fonte da verdade do agendamento são os alarmes do `AlarmManager`, e esses não se leem de volta:
 * quem quiser saber o que está marcado pergunta ao sistema (`adb shell dumpsys alarm`). Aqui fica a
 * escolha do utilizador — que decide se os alarmes se marcam ou não — e a marca da limpeza única do
 * WorkManager da versão anterior (ver [limpezaDoWorkManagerFeita]).
 */
private val Context.prefsNotificacoes: DataStore<Preferences> by
    preferencesDataStore(name = "notificacoes")

private val CHAVE_LIGADAS = booleanPreferencesKey("ligadas")

/**
 * Se a limpeza única dos pedidos antigos do WorkManager já foi feita.
 *
 * Até à versão anterior os avisos eram três pedidos do WorkManager. Esses pedidos continuam
 * guardados na base de dados do WorkManager depois de a app atualizar, e correriam em paralelo com
 * os alarmes novos — o utilizador via o mesmo aviso duas vezes. A limpeza faz-se uma vez por
 * instalação e fica marcada aqui.
 */
private val CHAVE_LIMPEZA_WORKMANAGER = booleanPreferencesKey("limpeza_workmanager")

class NotificacoesStore(private val context: Context) {

    /** Ligadas ou desligadas. Desligadas por omissão: ninguém recebe avisos sem os pedir. */
    fun observar(): Flow<Boolean> = context.prefsNotificacoes.data
        .catch { e ->
            // Um ficheiro de preferências ilegível não pode impedir o ecrã Mais de abrir.
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[CHAVE_LIGADAS] ?: false }

    suspend fun ligadas(): Boolean = observar().first()

    suspend fun definir(ligadas: Boolean) {
        context.prefsNotificacoes.edit { prefs -> prefs[CHAVE_LIGADAS] = ligadas }
    }

    /** Se os pedidos antigos do WorkManager já foram cancelados nesta instalação. */
    suspend fun limpezaDoWorkManagerFeita(): Boolean = context.prefsNotificacoes.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[CHAVE_LIMPEZA_WORKMANAGER] ?: false }
        .first()

    suspend fun marcarLimpezaDoWorkManager() {
        context.prefsNotificacoes.edit { prefs -> prefs[CHAVE_LIMPEZA_WORKMANAGER] = true }
    }
}
