package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * Os contadores Turnos e Folgas do rodapé da Escala — [contarTurnosEFolgas].
 *
 * A conta é a dos chips do mês (fase 5, ronda 10): uma troca de folga punha um chip CC num dia que
 * a escala dava como folga e o painel contava-o como folga. Aqui testa-se a função pura; o caminho
 * completo, com projeção e ausências, está em [PainelDaEscalaTest].
 */
class ContagemDoPainelTest {

    private fun tipo(id: Long, categoria: CategoriaTurno) = TipoTurno(
        id = id,
        nome = "Tipo $id",
        abreviatura = "T$id",
        cor = 0,
        categoria = categoria
    )

    private val CC = tipo(7, CategoriaTurno.TRABALHO)
    private val FOLGA = tipo(8, CategoriaTurno.FOLGA)
    private val FERIAS = tipo(10, CategoriaTurno.FERIAS)
    private val BAIXA = tipo(9, CategoriaTurno.BAIXA)
    private val FERIADO = tipo(12, CategoriaTurno.FERIADO)

    private val ausenciaDeFolga = Ausencia(tipoTurnoId = FOLGA.id, dataInicio = 0, dataFim = 0)
    private val ausenciaDeFerias = Ausencia(tipoTurnoId = FERIAS.id, dataInicio = 0, dataFim = 0)

    private fun contar(vararg dias: DiaDaContagem) = contarTurnosEFolgas(dias.toList())

    @Test
    fun `chip de trabalho conta turno`() {
        val contagem = contar(DiaDaContagem(CC))

        assertEquals(1, contagem.numTurnos)
        assertEquals(0, contagem.numFolgas)
    }

    @Test
    fun `chip de trabalho com ausencia efetiva nao conta turno`() {
        val contagem = contar(DiaDaContagem(CC, ausenciaDeFerias))

        assertEquals(0, contagem.numTurnos)
        assertEquals(0, contagem.numFolgas)
    }

    @Test
    fun `chip de folga conta folga mesmo com ausencia de folga`() {
        // A ausência de Folga conta em Folgas E em Ausências: a contagem das ausências é à parte e
        // este dia aparece nas duas.
        val contagem = contar(DiaDaContagem(FOLGA, ausenciaDeFolga))

        assertEquals(0, contagem.numTurnos)
        assertEquals(1, contagem.numFolgas)
    }

    @Test
    fun `ferias e baixa nao contam como turno nem folga`() {
        val contagem = contar(
            DiaDaContagem(FERIAS, ausenciaDeFerias),
            DiaDaContagem(BAIXA, Ausencia(tipoTurnoId = BAIXA.id, dataInicio = 0, dataFim = 0))
        )

        assertEquals(0, contagem.numTurnos)
        assertEquals(0, contagem.numFolgas)
    }

    @Test
    fun `feriado nao conta como turno nem folga`() {
        val contagem = contar(DiaDaContagem(FERIADO))

        assertEquals(0, contagem.numTurnos)
        assertEquals(0, contagem.numFolgas)
    }

    @Test
    fun `dia sem chip nao conta`() {
        val contagem = contar(DiaDaContagem(null), DiaDaContagem(null, ausenciaDeFolga))

        assertEquals(0, contagem.numTurnos)
        assertEquals(0, contagem.numFolgas)
    }

    @Test
    fun `um mes soma os dias`() {
        val contagem = contar(
            DiaDaContagem(CC),
            DiaDaContagem(CC),
            DiaDaContagem(CC, ausenciaDeFerias),
            DiaDaContagem(FOLGA),
            DiaDaContagem(FOLGA, ausenciaDeFolga),
            DiaDaContagem(FERIAS, ausenciaDeFerias),
            DiaDaContagem(FERIADO),
            DiaDaContagem(null)
        )

        assertEquals(2, contagem.numTurnos)
        assertEquals(2, contagem.numFolgas)
    }

    @Test
    fun `mes vazio conta zero`() {
        val contagem = contarTurnosEFolgas(emptyList())

        assertEquals(0, contagem.numTurnos)
        assertEquals(0, contagem.numFolgas)
    }
}
