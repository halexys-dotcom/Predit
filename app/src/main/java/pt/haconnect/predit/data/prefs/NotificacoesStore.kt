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
 * O valor guardado não é a fonte da verdade do agendamento (essa é o WorkManager, que persiste os
 * pedidos): é o que diz à app, no arranque, se deve voltar a agendá-los. Um telemóvel que limpe os
 * dados do WorkManager — ou uma versão nova da app a instalar-se por cima — perde os pedidos mas
 * não a escolha do utilizador.
 */
private val Context.prefsNotificacoes: DataStore<Preferences> by
    preferencesDataStore(name = "notificacoes")

private val CHAVE_LIGADAS = booleanPreferencesKey("ligadas")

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
}
