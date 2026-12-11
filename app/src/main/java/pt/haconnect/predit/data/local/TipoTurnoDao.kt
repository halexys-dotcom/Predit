package pt.haconnect.predit.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import pt.haconnect.predit.domain.model.CategoriaTurno

@Dao
interface TipoTurnoDao {

    @Query("SELECT * FROM tipo_turno WHERE ativo = 1 ORDER BY categoria, nome")
    fun observarAtivos(): Flow<List<TipoTurnoEntity>>

    @Query("SELECT * FROM tipo_turno ORDER BY ativo DESC, categoria, nome")
    fun observarTodos(): Flow<List<TipoTurnoEntity>>

    @Query("SELECT * FROM tipo_turno WHERE id = :id")
    suspend fun porId(id: Long): TipoTurnoEntity?

    @Insert
    suspend fun inserir(tipo: TipoTurnoEntity): Long

    @Update
    suspend fun atualizar(tipo: TipoTurnoEntity)

    /**
     * Corrige uma abreviatura já gravada, sem tocar nas outras linhas do catálogo.
     *
     * Só apanha as linhas que ainda dizem exactamente [antiga] e são da [categoria] indicada: uma
     * abreviatura escrita à mão pelo utilizador ("FÉRIAS", "Férias 2") não é mexida, e correr isto
     * outra vez não muda nada — escrever o mesmo valor não altera o que já lá está (idempotente).
     *
     * Quem chama é o arranque (`PreditApplication.garantirAbreviaturas`), com a lista
     * [ABREVIATURAS_A_CORRIGIR]: a semente só insere o tipo que falta, por isso uma abreviatura
     * antiga nunca seria substituída por lá.
     */
    @Query(
        "UPDATE tipo_turno SET abreviatura = :nova " +
            "WHERE categoria = :categoria AND abreviatura = :antiga"
    )
    suspend fun corrigirAbreviatura(categoria: CategoriaTurno, antiga: String, nova: String)

    @Query("UPDATE tipo_turno SET ativo = :ativo WHERE id = :id")
    suspend fun definirAtivo(id: Long, ativo: Boolean)

    /**
     * 12c C.4 — apaga definitivamente. Se o tipo estiver a ser usado em rotacao_slot, ausencia
     * ou dia_real (ON DELETE RESTRICT) o SQLite lança SQLiteConstraintException.
     */
    @Query("DELETE FROM tipo_turno WHERE id = :id")
    suspend fun apagar(id: Long)
}
