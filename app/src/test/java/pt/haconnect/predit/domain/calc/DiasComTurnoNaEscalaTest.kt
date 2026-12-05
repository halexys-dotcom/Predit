package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import pt.haconnect.predit.domain.model.CategoriaTurno
import java.time.LocalDate

/**
 * A contagem "dias com turno na escala" que o editor de ausências mostra e que o painel de
 * seleção da Escala repete.
 *
 * Os testes 3 e 4 do [ContagemAusenciaTest] fazem esta mesma conta à mão sobre o resultado do
 * `projetarIntervalo`. Aqui a conta é a função partilhada: os mesmos números (18 e 6) têm de
 * sair dela, senão os dois ecrãs passam a dizer coisas diferentes sobre a mesma escala.
 */
class DiasComTurnoNaEscalaTest {

    private val T = 100L // id do tipo Trabalho
    private val F = 200L // id do tipo Folga

    private val categorias = mapOf(
        T to CategoriaTurno.TRABALHO,
        F to CategoriaTurno.FOLGA
    )

    private val slots17 = listOf(
        T, T, T, T, F, F,
        T, T, T, T, F, F,
        T, T, T, T, F
    )

    private val aplicacao = AplicacaoVigente(
        validoDe = LocalDate.of(2026, 1, 1).toEpochDay(),
        validoAte = null,
        dataAncora = LocalDate.of(2026, 7, 1).toEpochDay(),
        slots = slots17
    )

    private val feriados = setOf(
        LocalDate.of(2026, 6, 4).toEpochDay(),
        LocalDate.of(2026, 6, 10).toEpochDay()
    )

    private fun intervalo(mesInicio: Int, diaInicio: Int, diaFim: Int): List<Long> =
        (LocalDate.of(2026, mesInicio, diaInicio).toEpochDay()..LocalDate.of(2026, mesInicio, diaFim).toEpochDay()).toList()

    @Test
    fun `mesma contagem do editor para 2026-06-03 a 2026-06-29`() {
        assertEquals(
            18,
            diasComTurnoNaEscala(
                intervalo(6, 3, 29),
                listOf(aplicacao),
                categorias,
                feriados
            )
        )
    }

    @Test
    fun `mesma contagem do editor para 2026-10-06 a 2026-10-12`() {
        assertEquals(
            6,
            diasComTurnoNaEscala(
                intervalo(10, 6, 12),
                listOf(aplicacao),
                categorias,
                feriados
            )
        )
    }

    @Test
    fun `selecao vazia da zero`() {
        assertEquals(0, diasComTurnoNaEscala(emptyList(), listOf(aplicacao), categorias, feriados))
    }

    @Test
    fun `sem rotacao em vigor nao ha dias com turno`() {
        assertEquals(0, diasComTurnoNaEscala(intervalo(6, 3, 29), emptyList(), categorias, feriados))
    }

    @Test
    fun `tipo projetado fora do catalogo nao conta`() {
        assertEquals(0, diasComTurnoNaEscala(intervalo(6, 3, 29), listOf(aplicacao), emptyMap(), feriados))
    }

    @Test
    fun `dias de folga projetados nao contam`() {
        val dias = intervalo(6, 3, 29)
        val folgas = dias.filter { projetarDia(it, listOf(aplicacao)).tipoTurnoId == F }

        assertFalse(folgas.isEmpty())
        assertEquals(0, diasComTurnoNaEscala(folgas, listOf(aplicacao), categorias, feriados))
    }

    @Test
    fun `feriado num dia de trabalho nao conta mas no dia sem feriado conta`() {
        val dia = LocalDate.of(2026, 6, 10).toEpochDay()

        assertEquals(1, diasComTurnoNaEscala(listOf(dia), listOf(aplicacao), categorias, emptySet()))
        assertEquals(0, diasComTurnoNaEscala(listOf(dia), listOf(aplicacao), categorias, feriados))
    }
}
