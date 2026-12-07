package pt.haconnect.predit.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RubricaDao {

    @Query("SELECT COUNT(*) FROM rubrica")
    suspend fun contar(): Int

    /** Contagem por código — a semente usa isto para inserir só o que falta. */
    @Query("SELECT COUNT(*) FROM rubrica WHERE codigo = :codigo")
    suspend fun contarPorCodigo(codigo: String): Int

    @Query("SELECT * FROM rubrica ORDER BY ordem ASC")
    fun observarTodas(): Flow<List<RubricaEntity>>

    @Query("SELECT * FROM rubrica WHERE codigo = :codigo LIMIT 1")
    suspend fun obterPorCodigo(codigo: String): RubricaEntity?

    @Insert
    suspend fun inserir(rubrica: RubricaEntity): Long

    /**
     * Renomeia uma rubrica já semeada. O nome pode mudar entre versões (a "Desconto de atraso"
     * passou a "Ausências" na 2.1.0) e o seeder não volta a inserir a linha: sem isto, quem
     * actualiza ficava com o nome antigo. Idempotente — só escreve quando o nome difere.
     */
    @Query("UPDATE rubrica SET nome = :nome WHERE codigo = :codigo AND nome <> :nome")
    suspend fun renomear(codigo: String, nome: String)

    /**
     * Actualiza as incidências de uma rubrica já semeada. Os flags podem mudar entre versões (o
     * complemento de baixa, COMP_BAIXA, era isento na 28i e passou a incidir SS e IRS em
     * 2026-10-21) e o seeder não volta a inserir a linha: sem isto, quem actualiza ficava com os
     * flags antigos. Idempotente — só escreve quando algum dos três difere.
     */
    @Query(
        "UPDATE rubrica SET incideSS = :incideSS, incideIRS = :incideIRS, " +
            "incideSindicato = :incideSindicato WHERE codigo = :codigo AND " +
            "(incideSS <> :incideSS OR incideIRS <> :incideIRS OR incideSindicato <> :incideSindicato)"
    )
    suspend fun atualizarIncidencia(
        codigo: String,
        incideSS: Boolean,
        incideIRS: Boolean,
        incideSindicato: Boolean
    )

    /**
     * Liga ou desliga uma rubrica da conferência, numa rubrica já semeada.
     *
     * 2026-12-05 (3.0.1-B): quem já tem a app não volta a receber a semente (o seeder só insere o
     * código que falta), e o ecrã para ligar a conferência (a Fase 8.3) nunca chegou. Sem este
     * UPDATE, as rubricas que a semente passou a ligar — FERIAS, NATAL, OUTROS e OUTROS_DESC —
     * ficavam desligadas para sempre em quem actualiza. Idempotente: escrever o mesmo valor não
     * muda nada.
     */
    @Query("UPDATE rubrica SET ativaConferencia = :ativa WHERE codigo = :codigo")
    suspend fun atualizarAtivaConferencia(codigo: String, ativa: Boolean)

    /** Apagar por id — os testes do recibo provam aqui o FK RESTRICT de recibo_linha. */
    @Query("DELETE FROM rubrica WHERE id = :id")
    suspend fun apagar(id: Long)
}
