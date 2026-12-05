package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * Que tipos o editor de ausências oferece e qual deles o painel usa ao marcar.
 *
 * Desde a 2.6 uma ausência nova é férias ou baixa — a folga e o feriado são dias da escala.
 * Mas uma ausência antiga de folga, aberta para corrigir a nota, tem de continuar a mostrar o
 * tipo que tem gravado: o editor não pode trocá-lo pelas costas.
 */
class TiposDeAusenciaTest {

    private val ferias = TipoTurno(
        id = 1, nome = "Férias", abreviatura = "FER", cor = 0xFF2980B9L,
        categoria = CategoriaTurno.FERIAS, ativo = true
    )
    private val baixa = TipoTurno(
        id = 2, nome = "Baixa médica", abreviatura = "BM", cor = 0xFF8E44ADL,
        categoria = CategoriaTurno.BAIXA, ativo = true
    )
    private val folga = TipoTurno(
        id = 3, nome = "Folga", abreviatura = "F", cor = 0xFF1ABC9CL,
        categoria = CategoriaTurno.FOLGA, ativo = true
    )
    private val feriado = TipoTurno(
        id = 4, nome = "Feriado", abreviatura = "FER", cor = 0xFF7F8C8DL,
        categoria = CategoriaTurno.FERIADO, ativo = true
    )
    private val feriasDesativada = TipoTurno(
        id = 5, nome = "Férias", abreviatura = "FER", cor = 0xFF2980B9L,
        categoria = CategoriaTurno.FERIAS, ativo = false
    )

    private val tipos = listOf(ferias, baixa, folga, feriado, feriasDesativada)

    @Test
    fun `ausencia nova so oferece ferias e baixa ativas`() {
        assertEquals(listOf(ferias, baixa), tiposAusenciaOferecidos(tipos))
    }

    @Test
    fun `editar uma ausencia de folga mantem a folga na lista`() {
        assertEquals(listOf(ferias, baixa, folga), tiposAusenciaOferecidos(tipos, folga))
    }

    @Test
    fun `editar uma ausencia de feriado mantem o feriado na lista`() {
        assertEquals(listOf(ferias, baixa, feriado), tiposAusenciaOferecidos(tipos, feriado))
    }

    @Test
    fun `editar uma ausencia de um tipo ja desativado mantem esse tipo`() {
        assertEquals(listOf(ferias, baixa, feriasDesativada), tiposAusenciaOferecidos(tipos, feriasDesativada))
    }

    @Test
    fun `editar uma ausencia de ferias nao duplica o tipo`() {
        assertEquals(listOf(ferias, baixa), tiposAusenciaOferecidos(tipos, ferias))
    }

    @Test
    fun `sem tipos ativos a lista fica vazia`() {
        assertTrue(tiposAusenciaOferecidos(listOf(folga, feriado, feriasDesativada)).isEmpty())
    }

    @Test
    fun `primeiro tipo ativo da categoria e o primeiro do catalogo`() {
        assertEquals(ferias, primeiroTipoAtivoDaCategoria(tipos, CategoriaTurno.FERIAS))
        assertEquals(baixa, primeiroTipoAtivoDaCategoria(tipos, CategoriaTurno.BAIXA))
    }

    @Test
    fun `primeiro tipo ativo salta os desativados`() {
        val catalogo = listOf(feriasDesativada, ferias, baixa)

        assertEquals(ferias, primeiroTipoAtivoDaCategoria(catalogo, CategoriaTurno.FERIAS))
    }

    @Test
    fun `sem tipo ativo da categoria nao ha nada para marcar`() {
        assertNull(primeiroTipoAtivoDaCategoria(listOf(folga, feriasDesativada), CategoriaTurno.FERIAS))
        assertNull(primeiroTipoAtivoDaCategoria(listOf(ferias), CategoriaTurno.BAIXA))
    }
}
