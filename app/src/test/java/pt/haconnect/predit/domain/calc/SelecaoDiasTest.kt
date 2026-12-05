package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Estado do modo de seleção da Escala: o que fica escolhido a cada toque e a cada toque longo.
 *
 * A regra que estes testes fixam é a que o painel mostra: o toque alterna e muda a âncora, o
 * toque longo estende o intervalo âncora…dia (para a frente ou para trás) e soma ao que já
 * estava. A seleção atravessa meses e anos — umas férias de Natal não param no dia 31.
 */
class SelecaoDiasTest {

    private fun dia(mes: Int, diaDoMes: Int, ano: Int = 2026): Long =
        LocalDate.of(ano, mes, diaDoMes).toEpochDay()

    @Test
    fun `entrar na selecao escolhe o dia e faz dele a ancora`() {
        val d10 = dia(12, 10)

        val selecao = entrarNaSelecao(d10)

        assertEquals(setOf(d10), selecao.dias)
        assertEquals(d10, selecao.ancora)
    }

    @Test
    fun `selecao nova esta vazia e sem ancora`() {
        val selecao = SelecaoDias()

        assertTrue(selecao.vazia)
        assertTrue(selecao.dias.isEmpty())
        assertNull(selecao.ancora)
    }

    @Test
    fun `alternar junta o dia e passa a ancora para ele`() {
        val d10 = dia(12, 10)
        val d12 = dia(12, 12)

        val selecao = alternarDia(entrarNaSelecao(d10), d12)

        assertEquals(setOf(d10, d12), selecao.dias)
        assertEquals(d12, selecao.ancora)
    }

    @Test
    fun `alternar num dia ja escolhido tira-o e deixa a ancora nele`() {
        val d10 = dia(12, 10)
        val d11 = dia(12, 11)
        val d12 = dia(12, 12)
        val comIntervalo = estenderSelecao(entrarNaSelecao(d10), d12)

        val selecao = alternarDia(comIntervalo, d11)

        assertEquals(setOf(d10, d12), selecao.dias)
        assertEquals(d11, selecao.ancora)
    }

    @Test
    fun `estender para a frente soma o intervalo todo incluindo as pontas`() {
        val d10 = dia(12, 10)
        val d11 = dia(12, 11)
        val d12 = dia(12, 12)

        val selecao = estenderSelecao(entrarNaSelecao(d10), d12)

        assertEquals(setOf(d10, d11, d12), selecao.dias)
        assertEquals(d10, selecao.ancora)
    }

    @Test
    fun `estender para tras soma o intervalo todo incluindo as pontas`() {
        val d8 = dia(12, 8)
        val d9 = dia(12, 9)
        val d10 = dia(12, 10)

        val selecao = estenderSelecao(entrarNaSelecao(d10), d8)

        assertEquals(setOf(d8, d9, d10), selecao.dias)
        assertEquals(d10, selecao.ancora)
    }

    @Test
    fun `estender soma ao que ja estava escolhido`() {
        val d1 = dia(12, 1)
        val d10 = dia(12, 10)
        val d11 = dia(12, 11)
        val d12 = dia(12, 12)
        val comDoisDias = alternarDia(entrarNaSelecao(d1), d10)

        val selecao = estenderSelecao(comDoisDias, d12)

        assertEquals(setOf(d1, d10, d11, d12), selecao.dias)
        assertEquals(d10, selecao.ancora)
    }

    @Test
    fun `estender sem ancora escolhe so o dia tocado`() {
        val d15 = dia(12, 15)

        val selecao = estenderSelecao(SelecaoDias(), d15)

        assertEquals(setOf(d15), selecao.dias)
        assertEquals(d15, selecao.ancora)
    }

    @Test
    fun `tirar o ultimo dia esvazia a selecao e fecha o modo`() {
        // Regra da fase 5, ronda 4: o modo não é um estado à parte — existe enquanto houver dias.
        // Tirar o último dia deixa a seleção vazia, e é isso que faz a barra inferior voltar.
        val d10 = dia(12, 10)

        val semDias = alternarDia(entrarNaSelecao(d10), d10)

        assertTrue(semDias.vazia)
        assertTrue(semDias.dias.isEmpty())
    }

    @Test
    fun `estender atravessa o fim do mes e do ano`() {
        val d30 = dia(12, 30)
        val selecao = estenderSelecao(
            entrarNaSelecao(d30),
            LocalDate.of(2027, 1, 2).toEpochDay()
        )

        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 30).toEpochDay(),
                LocalDate.of(2026, 12, 31).toEpochDay(),
                LocalDate.of(2027, 1, 1).toEpochDay(),
                LocalDate.of(2027, 1, 2).toEpochDay()
            ),
            selecao.dias.sorted()
        )
    }

    @Test
    fun `ancora nao anda ao estender - dois intervalos seguidos`() {
        val d10 = dia(12, 10)
        val d12 = dia(12, 12)
        val d14 = dia(12, 14)
        val primeiro = estenderSelecao(entrarNaSelecao(d10), d12)

        val segundo = estenderSelecao(primeiro, d14)

        assertEquals((d10..d14).toSet(), segundo.dias)
        assertEquals(d10, segundo.ancora)
    }
}
