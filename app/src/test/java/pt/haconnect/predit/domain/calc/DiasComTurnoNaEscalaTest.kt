package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    // --- fins de semana: as férias não os gastam ---
    //
    // Caso real: 25 a 28/09/2026 com sexta, sábado e domingo de trabalho e segunda de folga. O
    // painel conta 3 dias com turno; as férias só gastam a sexta, porque sábado e domingo passam a
    // folga efetiva em aplicarAusencias e diasConsumidos não os conta. Uma baixa conta os três.

    /** 25/09/2026 é sexta: um ciclo de 4 dias dá trabalho a sexta, sábado e domingo e folga à segunda. */
    private val aplicacaoQuatroDias = AplicacaoVigente(
        validoDe = LocalDate.of(2026, 1, 1).toEpochDay(),
        validoAte = null,
        dataAncora = LocalDate.of(2026, 9, 25).toEpochDay(),
        slots = listOf(T, T, T, F)
    )

    private val de25a28Setembro =
        (LocalDate.of(2026, 9, 25).toEpochDay()..LocalDate.of(2026, 9, 28).toEpochDay()).toList()

    @Test
    fun `sexta sabado e domingo de trabalho contam tres`() {
        assertEquals(
            3,
            diasComTurnoNaEscala(de25a28Setembro, listOf(aplicacaoQuatroDias), categorias, emptySet())
        )
    }

    @Test
    fun `ferias ignoram sabado e domingo e sobram so os dias uteis`() {
        assertEquals(
            1,
            diasComTurnoNaEscala(
                de25a28Setembro,
                listOf(aplicacaoQuatroDias),
                categorias,
                emptySet(),
                ignorarFimDeSemana = true
            )
        )
    }

    @Test
    fun `baixa conta o fim de semana como qualquer outro dia`() {
        // A flag por omissão é a contagem de sempre — é o que o editor usa com uma baixa escolhida.
        assertEquals(
            diasComTurnoNaEscala(de25a28Setembro, listOf(aplicacaoQuatroDias), categorias, emptySet()),
            diasComTurnoNaEscala(
                de25a28Setembro,
                listOf(aplicacaoQuatroDias),
                categorias,
                emptySet(),
                ignorarFimDeSemana = false
            )
        )
        assertEquals(3, diasComTurnoNaEscala(de25a28Setembro, listOf(aplicacaoQuatroDias), categorias, emptySet()))
    }

    @Test
    fun `a diferenca das duas contagens da os dias ao fim de semana`() {
        val total = diasComTurnoNaEscala(de25a28Setembro, listOf(aplicacaoQuatroDias), categorias, emptySet())
        val semFimDeSemana = diasComTurnoNaEscala(
            de25a28Setembro,
            listOf(aplicacaoQuatroDias),
            categorias,
            emptySet(),
            ignorarFimDeSemana = true
        )

        assertEquals(2, total - semFimDeSemana)
        assertEquals(
            "2 ao fim de semana: as férias não os gastam",
            textoFimDeSemanaDaSelecao(total - semFimDeSemana)
        )
    }

    @Test
    fun `selecao so de dias uteis nao tem dias ao fim de semana`() {
        // 21 a 25/09/2026 é segunda a sexta: às quintas-feiras o ciclo de 4 dias dá folga.
        val de21a25Setembro =
            (LocalDate.of(2026, 9, 21).toEpochDay()..LocalDate.of(2026, 9, 25).toEpochDay()).toList()
        val total = diasComTurnoNaEscala(de21a25Setembro, listOf(aplicacaoQuatroDias), categorias, emptySet())
        val semFimDeSemana = diasComTurnoNaEscala(
            de21a25Setembro,
            listOf(aplicacaoQuatroDias),
            categorias,
            emptySet(),
            ignorarFimDeSemana = true
        )

        assertEquals(4, total)
        assertEquals(total, semFimDeSemana)
        assertNull(textoFimDeSemanaDaSelecao(total - semFimDeSemana))
    }

    @Test
    fun `feriado nunca conta em nenhuma das duas contagens`() {
        // 26/09/2026 é sábado: feriado nele, a contagem toda desce a 2 e a sem fins de semana fica 1.
        val feriadoNoSabado = setOf(LocalDate.of(2026, 9, 26).toEpochDay())

        assertEquals(2, diasComTurnoNaEscala(de25a28Setembro, listOf(aplicacaoQuatroDias), categorias, feriadoNoSabado))
        assertEquals(
            1,
            diasComTurnoNaEscala(
                de25a28Setembro,
                listOf(aplicacaoQuatroDias),
                categorias,
                feriadoNoSabado,
                ignorarFimDeSemana = true
            )
        )
    }

    @Test
    fun `intervalo a atravessar o fim do ano continua a funcionar`() {
        // 30 e 31/12/2026 trabalha, 1/1/2027 (feriado) folga, 2/1/2027 é sábado e trabalha.
        val aplicacaoDoAnoNovo = AplicacaoVigente(
            validoDe = LocalDate.of(2026, 1, 1).toEpochDay(),
            validoAte = null,
            dataAncora = LocalDate.of(2026, 12, 30).toEpochDay(),
            slots = listOf(T, T, F, T)
        )
        val dias =
            (LocalDate.of(2026, 12, 30).toEpochDay()..LocalDate.of(2027, 1, 2).toEpochDay()).toList()
        val feriadosDeDoisAnos = feriadosNacionais(2026) + feriadosNacionais(2027)

        assertEquals(3, diasComTurnoNaEscala(dias, listOf(aplicacaoDoAnoNovo), categorias, feriadosDeDoisAnos))
        assertEquals(
            2,
            diasComTurnoNaEscala(
                dias,
                listOf(aplicacaoDoAnoNovo),
                categorias,
                feriadosDeDoisAnos,
                ignorarFimDeSemana = true
            )
        )
    }
}
