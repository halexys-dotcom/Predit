package pt.haconnect.predit.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import pt.haconnect.predit.data.local.TipoTurnoDao
import pt.haconnect.predit.data.local.TipoTurnoEntity
import pt.haconnect.predit.domain.model.TipoTurno

class TipoTurnoRepository(private val dao: TipoTurnoDao) {

    fun observarTodos(): Flow<List<TipoTurno>> {
        return dao.observarTodos().map { lista -> lista.map { it.paraModelo() } }
    }

    fun observarAtivos(): Flow<List<TipoTurno>> {
        return dao.observarAtivos().map { lista -> lista.map { it.paraModelo() } }
    }

    suspend fun porId(id: Long): TipoTurno? {
        return dao.porId(id)?.paraModelo()
    }

    /**
     * Os tipos de turno uma vez, para trabalhar com eles fora de um `Flow` (importação, cálculo).
     *
     * É o mesmo `Flow` de [observarTodos], lido uma vez: quem precisa dos tipos para uma operação
     * pontual não tem de ficar a recolher um fluxo que já não vai mudar.
     */
    suspend fun obterTodos(): List<TipoTurno> = observarTodos().first()

    suspend fun salvar(tipo: TipoTurno): Long {
        val entidade = tipo.paraEntidade()
        return if (tipo.id == 0L) {
            dao.inserir(entidade)
        } else {
            dao.atualizar(entidade)
            tipo.id
        }
    }

    suspend fun definirAtivo(id: Long, ativo: Boolean) {
        dao.definirAtivo(id, ativo)
    }

    /** 12c C.3 — apaga definitivamente; propaga SQLiteConstraintException se o tipo estiver em uso. */
    suspend fun apagar(id: Long) {
        dao.apagar(id)
    }

    private fun TipoTurnoEntity.paraModelo() = TipoTurno(
        id = id,
        nome = nome,
        abreviatura = abreviatura,
        cor = cor,
        emoji = emoji,
        inicioMin = inicioMin,
        fimMin = fimMin,
        pausaMin = pausaMin,
        categoria = categoria,
        ativo = ativo
    )

    private fun TipoTurno.paraEntidade() = TipoTurnoEntity(
        id = id,
        nome = nome,
        abreviatura = abreviatura,
        cor = cor,
        emoji = emoji,
        inicioMin = inicioMin,
        fimMin = fimMin,
        pausaMin = pausaMin,
        categoria = categoria,
        ativo = ativo
    )
}
