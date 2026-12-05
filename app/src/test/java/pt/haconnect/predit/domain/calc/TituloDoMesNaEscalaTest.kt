package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Month

/**
 * A escada do título "Mês Ano" da barra do calendário da Escala (fase 5, ronda 7).
 *
 * O ecrã mede o texto e desce degraus até caber: nome completo → 5 letras → 3 letras. Estes testes
 * fixam os três degraus para os doze meses e a ordem em que a escada os tenta, sem depender de
 * fontes nem de larguras: quem mede é o teste, através do `cabe` que se passa à função.
 *
 * O que se está a proteger é o "sem reticências": em nenhum degrau o texto pode levar "…", senão o
 * título volta a ser o que era antes desta ronda.
 */
class TituloDoMesNaEscalaTest {

    private val meses: List<Month> = Month.entries

    private val porExtenso = listOf(
        "Janeiro 2026",
        "Fevereiro 2026",
        "Março 2026",
        "Abril 2026",
        "Maio 2026",
        "Junho 2026",
        "Julho 2026",
        "Agosto 2026",
        "Setembro 2026",
        "Outubro 2026",
        "Novembro 2026",
        "Dezembro 2026"
    )

    private val aCincoLetras = listOf(
        "Janei 2026",
        "Fever 2026",
        "Março 2026",
        "Abril 2026",
        "Maio 2026",
        "Junho 2026",
        "Julho 2026",
        "Agost 2026",
        "Setem 2026",
        "Outub 2026",
        "Novem 2026",
        "Dezem 2026"
    )

    private val aTresLetras = listOf(
        "Jan 2026",
        "Fev 2026",
        "Mar 2026",
        "Abr 2026",
        "Mai 2026",
        "Jun 2026",
        "Jul 2026",
        "Ago 2026",
        "Set 2026",
        "Out 2026",
        "Nov 2026",
        "Dez 2026"
    )

    @Test
    fun `nome completo nos doze meses`() {
        meses.forEachIndexed { indice, mes ->
            assertEquals(porExtenso[indice], tituloDoMes(mes, 2026, DegrauDoTitulo.COMPLETO))
        }
    }

    @Test
    fun `mes a cinco letras nos doze meses`() {
        meses.forEachIndexed { indice, mes ->
            assertEquals(aCincoLetras[indice], tituloDoMes(mes, 2026, DegrauDoTitulo.CINCO_LETRAS))
        }
    }

    @Test
    fun `mes a tres letras nos doze meses`() {
        meses.forEachIndexed { indice, mes ->
            assertEquals(aTresLetras[indice], tituloDoMes(mes, 2026, DegrauDoTitulo.TRES_LETRAS))
        }
    }

    @Test
    fun `nenhum degrau leva reticencias`() {
        meses.forEach { mes ->
            DegrauDoTitulo.entries.forEach { degrau ->
                val texto = tituloDoMes(mes, 2026, degrau)
                assertFalse(texto, texto.contains("…"))
                assertFalse(texto, texto.contains("..."))
            }
        }
    }

    @Test
    fun `escolhe o nome completo quando cabe`() {
        val escolha = escolherTituloDoMes(Month.DECEMBER, 2026) { true }

        assertEquals(TituloEscolhido("Dezembro 2026", DegrauDoTitulo.COMPLETO), escolha)
    }

    @Test
    fun `desce a cinco letras quando o nome completo nao cabe`() {
        // "Dezem 2026" tem 10 caracteres, "Dezembro 2026" tem 13: só o degrau do meio entra.
        val escolha = escolherTituloDoMes(Month.DECEMBER, 2026) { it.length <= 10 }

        assertEquals(TituloEscolhido("Dezem 2026", DegrauDoTitulo.CINCO_LETRAS), escolha)
    }

    @Test
    fun `desce a tres letras quando o nome a cinco tambem nao cabe`() {
        val escolha = escolherTituloDoMes(Month.SEPTEMBER, 2026) { it.length <= 8 }

        assertEquals(TituloEscolhido("Set 2026", DegrauDoTitulo.TRES_LETRAS), escolha)
    }

    @Test
    fun `sem degrau que caiba fica no ultimo e sem reticencias`() {
        val escolha = escolherTituloDoMes(Month.NOVEMBER, 2026) { false }

        assertEquals(TituloEscolhido("Nov 2026", DegrauDoTitulo.TRES_LETRAS), escolha)
        assertFalse(escolha.texto.contains("…"))
    }

    @Test
    fun `mes de cinco letras ou menos fica inteiro no degrau do meio`() {
        listOf(Month.MARCH, Month.APRIL, Month.MAY, Month.JUNE, Month.JULY).forEach { mes ->
            assertEquals(
                tituloDoMes(mes, 2026, DegrauDoTitulo.COMPLETO),
                tituloDoMes(mes, 2026, DegrauDoTitulo.CINCO_LETRAS)
            )
        }
    }

    @Test
    fun `descricao de acessibilidade leva sempre o nome completo`() {
        // O que se vê em dezembro pode ser "Dez 2026"; o que se ouve é "Dezembro 2026".
        assertEquals("Dezembro 2026", tituloCompletoDoMes(Month.DECEMBER, 2026))
        assertEquals("Março 2026", tituloCompletoDoMes(Month.MARCH, 2026))
    }

    @Test
    fun `o ano entra em todos os degraus`() {
        meses.forEach { mes ->
            DegrauDoTitulo.entries.forEach { degrau ->
                assertEquals(true, tituloDoMes(mes, 2027, degrau).endsWith(" 2027"))
            }
        }
    }
}
