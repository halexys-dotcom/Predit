package pt.haconnect.predit.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Ficheiro de preferências dos avisos de turno.
 *
 * Um ficheiro só para isto, como o [CodigosAusenciaStore]: nem o pedido de autorização nem a
 * limpeza da versão anterior são dados do domínio — o esquema Room não muda por causa de um
 * diálogo.
 *
 * **Não há aqui "ligado/desligado".** Quem liga e desliga os avisos são as Definições do Android
 * (ver `NotificationHelper.avisosAtivos`): o estado pergunta-se ao sistema, não se guarda. O que
 * fica aqui é a marca de que o pedido de autorização já foi feito uma vez
 * ([pedidoInicialFeito]) — para não voltar a aparecer — e a marca da limpeza única do WorkManager
 * da versão anterior (ver [limpezaDoWorkManagerFeita]).
 */
private val Context.prefsNotificacoes: DataStore<Preferences> by
    preferencesDataStore(name = "notificacoes")

/**
 * Se os avisos já foram pedidos ao utilizador uma vez.
 *
 * Fica marcado em qualquer resposta, incluindo "Agora não": a app pergunta uma vez, no primeiro
 * arranque e uma vez a quem atualiza. Depois disso, mudar de ideias faz-se nas Definições do
 * telemóvel, e a app segue o que lá estiver.
 */
private val CHAVE_PEDIDO_INICIAL = booleanPreferencesKey("pedido_inicial_feito")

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

    /** Se o pedido de autorização dos avisos já foi feito ao utilizador. */
    suspend fun pedidoInicialFeito(): Boolean = context.prefsNotificacoes.data
        .catch { e ->
            // Um ficheiro de preferências ilegível não pode impedir a app de abrir: sem a marca,
            // no pior caso, o pedido volta a aparecer uma vez.
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[CHAVE_PEDIDO_INICIAL] ?: false }
        .first()

    suspend fun marcarPedidoInicialFeito() {
        context.prefsNotificacoes.edit { prefs -> prefs[CHAVE_PEDIDO_INICIAL] = true }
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
