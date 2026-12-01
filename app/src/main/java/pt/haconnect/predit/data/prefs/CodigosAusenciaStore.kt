package pt.haconnect.predit.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import pt.haconnect.predit.domain.importacao.DestinoCodigo
import pt.haconnect.predit.domain.importacao.destinoDoTexto
import pt.haconnect.predit.domain.importacao.paraTexto

/**
 * Ficheiro de preferências das correspondências `código do portal → tipo`.
 *
 * Um ficheiro só para isto, e não a base de dados: é uma preferência da importação, não um dado do
 * domínio — o esquema Room não muda por causa de um código novo.
 */
private val Context.codigosAusencia: DataStore<Preferences> by
    preferencesDataStore(name = "codigos_ausencia")

/** O prefixo das chaves. Sem ele, uma preferência futura com outro sentido colidia com um código. */
private const val PREFIXO = "codigo_"

/**
 * Guarda a correspondência entre os códigos que o portal usa (`FFERIAS`, `FEST`, ...) e os tipos do
 * catálogo, para o utilizador só ter de responder uma vez.
 *
 * O valor guardado é o id do tipo (ver [paraTexto]), e não o nome: se ele renomear o tipo, a
 * correspondência continua certa — o nome muda, a linha não.
 */
class CodigosAusenciaStore(private val context: Context) {

    /** As correspondências já guardadas, por código. Vazio na primeira importação. */
    suspend fun ler(): Map<String, DestinoCodigo> =
        context.codigosAusencia.data
            .map { prefs ->
                prefs.asMap().mapNotNull { (chave, valor) ->
                    val codigo = chave.name.removePrefix(PREFIXO)
                    if (codigo == chave.name) return@mapNotNull null
                    val destino = destinoDoTexto(valor as? String) ?: return@mapNotNull null
                    codigo to destino
                }.toMap()
            }
            .first()

    /** Grava a escolha de um código. As escritas do DataStore são serializadas por ele próprio. */
    suspend fun guardar(codigo: String, destino: DestinoCodigo) {
        if (codigo.isBlank()) return
        context.codigosAusencia.edit { prefs ->
            prefs[stringPreferencesKey(PREFIXO + codigo)] = destino.paraTexto()
        }
    }
}