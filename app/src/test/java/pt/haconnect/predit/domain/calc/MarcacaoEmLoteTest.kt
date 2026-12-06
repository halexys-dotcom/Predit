package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import java.time.LocalDate

/**
 * Do lote de dias escolhidos para as ausências gravadas: troços, dias que ficam de fora e o
 * texto que o painel mostra.
 *
 * O que se grava e o que se lê têm de contar a mesma história: se o painel diz "15 a 22 de
 * dezembro" mas grava três registos separados, a lista de Ausências fica ilegível.
 */
class MarcacaoEmLoteTest {

    private fun dia(mes: Int, diaDoMes: Int, ano: Int = 2026): Long =
        LocalDate.of(ano, mes, diaDoMes).toEpochDay()

    private fun dias(vararg diasDoMes: Int): List<Long> = diasDoMes.map { dia(12, it) }

    // --- troços ---

    @Test
    fun `sem dias nao ha trocos`() {
        assertTrue(trocosSeguidos(emptyList()).isEmpty())
    }

    @Test
    fun `dias soltos sao um troco cada`() {
        assertEquals(
            listOf(Troco(dia(12, 3), dia(12, 3)), Troco(dia(12, 7), dia(12, 7)), Troco(dia(12, 20), dia(12, 20))),
            trocosSeguidos(dias(3, 7, 20))
        )
    }

    @Test
    fun `dois dias seguidos sao um so troco`() {
        assertEquals(
            listOf(Troco(dia(12, 15), dia(12, 16))),
            trocosSeguidos(dias(15, 16))
        )
    }

    @Test
    fun `a ordem de entrada nao conta e trocos separados ficam separados`() {
        assertEquals(
            listOf(Troco(dia(12, 3), dia(12, 4)), Troco(dia(12, 20), dia(12, 20))),
            trocosSeguidos(dias(20, 3, 4))
        )
    }

    @Test
    fun `um troco atravessa o fim do mes`() {
        assertEquals(
            listOf(Troco(LocalDate.of(2026, 12, 30).toEpochDay(), LocalDate.of(2027, 1, 2).toEpochDay())),
            trocosSeguidos(
                listOf(
                    LocalDate.of(2026, 12, 30).toEpochDay(),
                    LocalDate.of(2026, 12, 31).toEpochDay(),
                    LocalDate.of(2027, 1, 1).toEpochDay(),
                    LocalDate.of(2027, 1, 2).toEpochDay()
                )
            )
        )
    }

    // --- dias que ficam de fora ---

    @Test
    fun `dias dentro de uma ausencia ficam de fora e os outros ficam`() {
        val ausencia = Ausencia(tipoTurnoId = 1, dataInicio = dia(12, 17), dataFim = dia(12, 18))

        assertEquals(dias(15, 16, 19, 20), diasSemAusencia(dias(15, 16, 17, 18, 19, 20), listOf(ausencia)))
    }

    @Test
    fun `sem ausencias fica tudo`() {
        assertEquals(dias(3, 7, 20), diasSemAusencia(dias(3, 7, 20), emptyList()))
    }

    @Test
    fun `ausencia fora da selecao nao tira dias`() {
        val ausencia = Ausencia(
            tipoTurnoId = 1,
            dataInicio = LocalDate.of(2026, 1, 5).toEpochDay(),
            dataFim = LocalDate.of(2026, 1, 9).toEpochDay()
        )

        assertEquals(dias(3, 7), diasSemAusencia(dias(3, 7), listOf(ausencia)))
    }

    @Test
    fun `uma ausencia de um dia tira so esse dia`() {
        val ausencia = Ausencia(tipoTurnoId = 1, dataInicio = dia(12, 16), dataFim = dia(12, 16))

        assertEquals(dias(15, 17), diasSemAusencia(dias(15, 16, 17), listOf(ausencia)))
    }

    @Test
    fun `duas ausencias juntas tiram os dias das duas`() {
        val ferias = Ausencia(tipoTurnoId = 1, dataInicio = dia(12, 10), dataFim = dia(12, 11))
        val baixa = Ausencia(tipoTurnoId = 2, dataInicio = dia(12, 14), dataFim = dia(12, 14))

        assertEquals(
            dias(9, 12, 13),
            diasSemAusencia(dias(9, 10, 11, 12, 13, 14), listOf(ferias, baixa))
        )
    }

    // --- texto das datas ---

    @Test
    fun `sem dias nao ha texto`() {
        assertEquals("", textoDasDatas(emptyList()))
    }

    @Test
    fun `um dia le-se por extenso`() {
        assertEquals("15 de dezembro", textoDasDatas(dias(15)))
    }

    @Test
    fun `dois dias seguidos leem-se com e`() {
        assertEquals("15 e 16 de dezembro", textoDasDatas(dias(15, 16)))
    }

    @Test
    fun `tres ou mais dias seguidos resumem-se com a`() {
        assertEquals("15 a 22 de dezembro", textoDasDatas(dias(15, 16, 17, 18, 19, 20, 21, 22)))
    }

    @Test
    fun `dias soltos no mesmo mes listam-se com virgulas e e`() {
        assertEquals("3, 7 e 20 de dezembro", textoDasDatas(dias(3, 7, 20)))
    }

    @Test
    fun `dois dias soltos no mesmo mes leem-se com e`() {
        assertEquals("3 e 20 de dezembro", textoDasDatas(dias(3, 20)))
    }

    @Test
    fun `trocos seguidos misturados com dias soltos mantem a ordem`() {
        assertEquals("3, 7, 20 e 21 de dezembro", textoDasDatas(dias(20, 3, 7, 21)))
    }

    @Test
    fun `a atravessar meses cada data leva o seu mes`() {
        assertEquals(
            "15 de novembro e 3 de dezembro",
            textoDasDatas(
                listOf(
                    LocalDate.of(2026, 11, 15).toEpochDay(),
                    LocalDate.of(2026, 12, 3).toEpochDay()
                )
            )
        )
    }

    @Test
    fun `um troco a atravessar meses le-se com a`() {
        assertEquals(
            "29 de novembro a 1 de dezembro",
            textoDasDatas(
                listOf(
                    LocalDate.of(2026, 11, 29).toEpochDay(),
                    LocalDate.of(2026, 11, 30).toEpochDay(),
                    LocalDate.of(2026, 12, 1).toEpochDay()
                )
            )
        )
    }

    @Test
    fun `a atravessar anos cada data leva o ano e o mes abreviado`() {
        assertEquals(
            "30 dez 2026 e 2 jan 2027",
            textoDasDatas(
                listOf(
                    LocalDate.of(2026, 12, 30).toEpochDay(),
                    LocalDate.of(2027, 1, 2).toEpochDay()
                )
            )
        )
    }

    // --- títulos e avisos ---

    @Test
    fun `um troco a atravessar o ano leva o ano nas duas pontas`() {
        assertEquals(
            "30 dez 2026 a 1 jan 2027",
            textoDasDatas(
                listOf(
                    LocalDate.of(2026, 12, 30).toEpochDay(),
                    LocalDate.of(2026, 12, 31).toEpochDay(),
                    LocalDate.of(2027, 1, 1).toEpochDay()
                )
            )
        )
    }

    @Test
    fun `varios trocos a atravessar o ano continuam curtos`() {
        assertEquals(
            "30 dez 2026, 2 jan 2027 e 5 jan 2027",
            textoDasDatas(
                listOf(
                    LocalDate.of(2026, 12, 30).toEpochDay(),
                    LocalDate.of(2027, 1, 2).toEpochDay(),
                    LocalDate.of(2027, 1, 5).toEpochDay()
                )
            )
        )
    }

    @Test
    fun `titulo no singular e no plural`() {
        assertEquals("1 dia selecionado", tituloDaSelecao(1))
        assertEquals("3 dias selecionados", tituloDaSelecao(3))
    }

    @Test
    fun `aviso de dias com ausencia no singular e no plural`() {
        assertEquals("1 já tem ausência e fica de fora", textoDiasComAusencia(1))
        assertEquals("2 já têm ausência e ficam de fora", textoDiasComAusencia(2))
    }

    // --- nota dos dias ao fim de semana ---

    @Test
    fun `nota do fim de semana no singular e no plural`() {
        assertEquals("1 ao fim de semana: as férias não o gastam", textoFimDeSemanaDaSelecao(1))
        assertEquals("2 ao fim de semana: as férias não os gastam", textoFimDeSemanaDaSelecao(2))
    }

    @Test
    fun `sem dias ao fim de semana nao ha nota`() {
        assertNull(textoFimDeSemanaDaSelecao(0))
    }
}
