package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import java.time.LocalDate
import java.time.YearMonth

/**
 * A regra do subsídio de férias (v2.1.1): a linha mostra-se quando há férias no próprio mês ou no
 * mês seguinte. Exemplo do utilizador: férias de 10 a 24 de agosto mostram o subsídio em julho e
 * em agosto, e escondem-no em setembro.
 */
class SubsidiosTest {

    private val ferias = 1L
    private val baixa = 2L
    private val categorias = mapOf(
        ferias to CategoriaTurno.FERIAS,
        baixa to CategoriaTurno.BAIXA
    )

    /** Férias de 10 a 24 de agosto de 2026, a ausência do exemplo. */
    private val feriasDeAgosto = listOf(
        Ausencia(tipoTurnoId = ferias, dataInicio = dia(2026, 8, 10), dataFim = dia(2026, 8, 24))
    )

    @Test
    fun `ferias em agosto mostram o subsidio em julho e em agosto`() {
        assertTrue(temFeriasNoMesOuSeguinte(feriasDeAgosto, categorias, YearMonth.of(2026, 7)))
        assertTrue(temFeriasNoMesOuSeguinte(feriasDeAgosto, categorias, YearMonth.of(2026, 8)))
    }

    @Test
    fun `ferias em agosto nao mostram o subsidio em junho nem em setembro`() {
        assertFalse(temFeriasNoMesOuSeguinte(feriasDeAgosto, categorias, YearMonth.of(2026, 6)))
        assertFalse(temFeriasNoMesOuSeguinte(feriasDeAgosto, categorias, YearMonth.of(2026, 9)))
    }

    /**
     * Não é só o mês de início que conta: uma ausência que começa já no mês seguinte, no último
     * dia, também põe o subsídio à vista no mês corrente. E o mesmo do lado oposto: férias que
     * acabam no primeiro dia do mês contam nesse mês.
     */
    @Test
    fun `basta a ausencia tocar no mes ou no seguinte`() {
        val noUltimoDiaDeSetembro = listOf(
            Ausencia(tipoTurnoId = ferias, dataInicio = dia(2026, 9, 30), dataFim = dia(2026, 10, 9))
        )
        assertTrue(
            temFeriasNoMesOuSeguinte(noUltimoDiaDeSetembro, categorias, YearMonth.of(2026, 8))
        )

        val acabaNoPrimeiroDia = listOf(
            Ausencia(tipoTurnoId = ferias, dataInicio = dia(2026, 7, 25), dataFim = dia(2026, 8, 1))
        )
        assertTrue(temFeriasNoMesOuSeguinte(acabaNoPrimeiroDia, categorias, YearMonth.of(2026, 8)))
    }

    /**
     * Só as férias contam: uma baixa médica no mês não faz aparecer o subsídio de férias. A
     * categoria vem do tipo de turno da ausência, não do dia.
     */
    @Test
    fun `ausencia que nao e ferias nao mostra o subsidio`() {
        val baixaDeAgosto = listOf(
            Ausencia(tipoTurnoId = baixa, dataInicio = dia(2026, 8, 10), dataFim = dia(2026, 8, 24))
        )
        assertFalse(temFeriasNoMesOuSeguinte(baixaDeAgosto, categorias, YearMonth.of(2026, 8)))
    }

    /** Sem catálogo de tipos não se sabe o que é a ausência: não se mostra nada. */
    @Test
    fun `sem tipos conhecidos nao mostra o subsidio`() {
        assertFalse(temFeriasNoMesOuSeguinte(feriasDeAgosto, emptyMap(), YearMonth.of(2026, 8)))
    }

    /** Sem ausências nenhumas, o subsídio de férias não se desenha em nenhum mês. */
    @Test
    fun `sem ausencias nao mostra o subsidio`() {
        assertFalse(temFeriasNoMesOuSeguinte(emptyList(), categorias, YearMonth.of(2026, 8)))
    }

    /**
     * A regra dos 50 % (2026-11-21): em Portugal o subsídio de férias paga-se todo de uma vez ou em
     * duas metades (50 % + 50 %), por isso quem já recebeu metade ou mais não vai receber um
     * remanescente — o subsídio fecha e o estimado fica a 0,00. Abaixo de metade ainda é o caso das
     * prestações e dos duodécimos, e o estimador mostra o que falta.
     */
    @Test
    fun `o subsidio de ferias fecha a partir de metade do direito do ano`() {
        val direito = 11_379_800L    // 1 137,98 € — o vencimento base de 2026, um ano inteiro
        assertFalse(subsidioFeriasLiquidado(0L, direito))           // nada pago: ainda não fecha
        assertFalse(subsidioFeriasLiquidado(5_689_800L, direito))   // 568,98 € — um cêntimo abaixo
        assertTrue(subsidioFeriasLiquidado(5_689_900L, direito))    // 568,99 € — metade exata
        assertTrue(subsidioFeriasLiquidado(8_276_200L, direito))    // 827,62 € — o recibo de outubro
    }

    /**
     * A regra do Natal (2026-12-05): ao contrário das férias, o limiar é o **direito inteiro**. Em
     * 2026 o Natal foi pago em novembro (758,65 €, a antecipação do Despacho n.º 12523-A/2026) e o
     * direito do ano era 689,02 €: o subsídio está liquidado e dezembro não volta a estimá-lo. Um
     * cêntimo abaixo do direito ainda é dinheiro a receber; nada pago nunca liquida.
     */
    @Test
    fun `o subsidio de natal fecha quando o pago cobre o direito do ano`() {
        val direito = 6_890_200L      // 689,02 € — o direito do ano no caso de dezembro de 2026
        assertFalse(subsidioNatalLiquidado(0L, direito))          // nada pago: mostra o direito
        assertFalse(subsidioNatalLiquidado(6_890_199L, direito))  // um cêntimo abaixo: ainda falta
        assertTrue(subsidioNatalLiquidado(6_890_200L, direito))   // o direito exato: fechou
        assertTrue(subsidioNatalLiquidado(7_586_500L, direito))   // 758,65 € — o recibo de novembro
    }

    /**
     * O que falta receber: o direito menos o já pago, nunca abaixo de zero (um pagamento a mais não
     * dá um subsídio negativo). É esta a conta que dezembro mostra quando o recibo do mês não traz
     * o Natal.
     */
    @Test
    fun `o natal em falta desconta o ja pago e nunca fica negativo`() {
        val direito = 6_890_200L
        assertEquals(direito, natalEmFalta(direito, 0L))              // nada pago: o direito
        assertEquals(3_890_200L, natalEmFalta(direito, 3_000_000L))   // 689,02 − 300,00 = 389,02
        assertEquals(0L, natalEmFalta(direito, direito))              // pago tudo: zero
        assertEquals(0L, natalEmFalta(direito, 7_586_500L))           // pago a mais: zero
    }

    /**
     * O já pago **negativo** (2026-12-05) — o estorno de um pagamento lançado a mais num mês
     * anterior — conta como zero na conta do Natal.
     *
     * A soma do ViewModel (`totalJaPagoNoAno`) continua sem limite: um estorno gravado a negativo
     * desconta mesmo, porque é a verdade do que foi pago naquele mês. O clamp fica no cálculo do
     * Natal: sem ele, `689,02 − (−758,65)` dava 1 447,67 € de subsídio a receber — dinheiro que
     * ninguém vai receber. Nem liquida o subsídio (quem deve à empresa não o recebeu) nem o aumenta:
     * o que falta receber é o direito do ano. Sem direito, continua a zero.
     */
    @Test
    fun `o natal ja pago negativo conta como zero`() {
        val direito = 6_890_200L      // 689,02 €

        assertFalse(subsidioNatalLiquidado(-7_586_500L, direito))   // −758,65: não recebeu nada
        assertFalse(subsidioNatalLiquidado(-1L, direito))           // −0,01: idem

        assertEquals(direito, natalEmFalta(direito, -7_586_500L))   // o direito, não direito + 758,65
        assertEquals(direito, natalEmFalta(direito, -1L))           // o direito, não direito + 0,01
        assertEquals(0L, natalEmFalta(0L, -7_586_500L))             // sem direito: zero
    }

    private fun dia(ano: Int, mes: Int, dia: Int): Long =
        LocalDate.of(ano, mes, dia).toEpochDay()
}
