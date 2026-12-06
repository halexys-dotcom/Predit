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
 * Desde a 2.6 uma ausência nova era só férias ou baixa; a 3.0 devolve a **folga** à lista (a troca
 * de folga: dar a folga num dia que a escala dava como turno). O feriado continua de fora — é um
 * dia da escala. O que a 2.6 fixou e se mantém: uma ausência antiga de feriado, de folga
 * desativada ou de férias desativada, aberta para corrigir a nota, continua a mostrar o tipo que
 * tem gravado — o editor não lho pode trocar pelas costas.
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
    private val folgaDesativada = TipoTurno(
        id = 6, nome = "Folga antiga", abreviatura = "F", cor = 0xFF1ABC9CL,
        categoria = CategoriaTurno.FOLGA, ativo = false
    )

    private val tipos = listOf(ferias, baixa, folga, feriado, feriasDesativada)

    @Test
    fun `ausencia nova oferece ferias baixa e folga ativas`() {
        assertEquals(listOf(ferias, baixa, folga), tiposAusenciaOferecidos(tipos))
    }

    @Test
    fun `a folga entra pela ordem do catalogo e nao no fim`() {
        // Catálogo com a folga à frente de tudo: é o catálogo que ordena, não a categoria.
        val catalogo = listOf(folga, baixa, ferias)

        assertEquals(listOf(folga, baixa, ferias), tiposAusenciaOferecidos(catalogo))
    }

    @Test
    fun `uma folga desativada nao e oferecida`() {
        assertEquals(
            listOf(ferias, baixa, folga),
            tiposAusenciaOferecidos(tipos + folgaDesativada)
        )
    }

    @Test
    fun `o feriado nunca e oferecido como ausencia nova`() {
        assertEquals(
            listOf(ferias, baixa, folga),
            tiposAusenciaOferecidos(listOf(feriado, ferias, baixa, folga))
        )
    }

    @Test
    fun `editar uma ausencia de feriado mantem o feriado na lista`() {
        assertEquals(listOf(ferias, baixa, folga, feriado), tiposAusenciaOferecidos(tipos, feriado))
    }

    @Test
    fun `editar uma ausencia de folga nao duplica o tipo`() {
        assertEquals(listOf(ferias, baixa, folga), tiposAusenciaOferecidos(tipos, folga))
    }

    @Test
    fun `editar uma ausencia de um tipo ja desativado mantem esse tipo`() {
        assertEquals(listOf(ferias, baixa, folga, feriasDesativada), tiposAusenciaOferecidos(tipos, feriasDesativada))
    }

    @Test
    fun `editar uma folga ja desativada mantem a folga na lista`() {
        assertEquals(
            listOf(ferias, baixa, folga, folgaDesativada),
            tiposAusenciaOferecidos(tipos + folgaDesativada, folgaDesativada)
        )
    }

    @Test
    fun `editar uma ausencia de ferias nao duplica o tipo`() {
        assertEquals(listOf(ferias, baixa, folga), tiposAusenciaOferecidos(tipos, ferias))
    }

    @Test
    fun `com so uma folga ativa a lista e so a folga`() {
        // O que a 2.6 dizia ser lista vazia (a folga não contava) é hoje a troca de folga.
        assertEquals(
            listOf(folga),
            tiposAusenciaOferecidos(listOf(folga, feriado, feriasDesativada))
        )
    }

    @Test
    fun `sem tipos de ausencia ativos a lista fica vazia`() {
        assertTrue(
            tiposAusenciaOferecidos(listOf(feriado, feriasDesativada, folgaDesativada)).isEmpty()
        )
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
