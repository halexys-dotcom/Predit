package pt.haconnect.predit.ui.turnos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * A grelha de cores do editor de turnos (v2.6, fase 4 — acerto), fixada em JUnit:
 * - são as 24 de [PALETA_CORES], pela ordem da paleta, em três linhas de oito — a paleta fica
 *   inteira, é ela a única definição das cores que a app grava;
 * - a sugestão de um turno novo é a primeira cor que nenhum outro turno ativo usa;
 * - a cor do turno que se está a editar não conta como "em uso" (o que a marca é o contorno);
 * - uma cor fora da paleta continua a ser desenhável, só não tem nome nem entra na sugestão.
 */
class CoresDoEditorTest {

    private fun turno(
        id: Long,
        nome: String,
        cor: Long,
        ativo: Boolean = true
    ) = TipoTurno(
        id = id,
        nome = nome,
        abreviatura = nome.take(6).uppercase(),
        cor = cor,
        categoria = CategoriaTurno.TRABALHO,
        ativo = ativo
    )

    @Test
    fun `sao vinte e quatro cores`() {
        assertEquals(24, CORES_DO_EDITOR.size)
    }

    @Test
    fun `tres linhas de oito`() {
        assertEquals(3, CORES_DO_EDITOR.chunked(CORES_POR_LINHA).size)
        assertTrue(CORES_DO_EDITOR.chunked(CORES_POR_LINHA).all { it.size == CORES_POR_LINHA })
    }

    @Test
    fun `a grelha e a paleta pela mesma ordem`() {
        // A ordem da grelha é a ordem em que as cores se oferecem (e por isso a ordem da sugestão):
        // andar a mexer numa lista e não na outra mudava a sugestão sem ninguém dar por isso.
        assertEquals(PALETA_CORES, CORES_DO_EDITOR.map { it.hex })
    }

    @Test
    fun `todas saem da paleta`() {
        CORES_DO_EDITOR.forEach { cor ->
            assertTrue("${cor.nome} não está em PALETA_CORES", cor.hex in PALETA_CORES)
        }
    }

    @Test
    fun `sem cores repetidas`() {
        assertEquals(CORES_DO_EDITOR.size, CORES_DO_EDITOR.map { it.hex }.toSet().size)
        assertEquals(CORES_DO_EDITOR.size, CORES_DO_EDITOR.map { it.nome }.toSet().size)
    }

    @Test
    fun `cor livre sugerida e a primeira que ninguem usa`() {
        val primeira = CORES_DO_EDITOR[0].hex
        val segunda = CORES_DO_EDITOR[1].hex
        val terceira = CORES_DO_EDITOR[2].hex

        assertEquals(primeira, corSugerida(emptySet()))
        assertEquals(terceira, corSugerida(setOf(primeira, segunda)))
    }

    @Test
    fun `com todas usadas a sugestao repete a primeira`() {
        // Paleta toda ocupada é uma situação legítima (mais turnos do que cores): repetir é melhor
        // do que deixar o utilizador sem sugestão nenhuma.
        val todas = CORES_DO_EDITOR.map { it.hex }.toSet()
        assertEquals(CORES_DO_EDITOR[0].hex, corSugerida(todas))
    }

    @Test
    fun `cor do proprio turno nao conta como em uso`() {
        val doOutro = CORES_DO_EDITOR[0].hex
        val doProprio = CORES_DO_EDITOR[1].hex
        val tipos = listOf(
            turno(7, "Noite", doProprio),
            turno(9, "Tarde", doOutro)
        )

        val emUso = coresEmUsoPorOutrosTurnos(tipos, turnoEmEdicaoId = 7)

        assertEquals(mapOf(doOutro to "Tarde"), emUso)
        assertFalse(mostraPontinho(doProprio, emUso.keys, corSelecionada = doProprio))
    }

    @Test
    fun `turnos desativados e o turno novo nao ocupam cor`() {
        val tipos = listOf(
            turno(3, "Antigo", CORES_DO_EDITOR[0].hex, ativo = false),
            turno(4, "Folga", CORES_DO_EDITOR[1].hex, ativo = false)
        )

        assertTrue(coresEmUsoPorOutrosTurnos(tipos, turnoEmEdicaoId = 0).isEmpty())
        assertEquals(CORES_DO_EDITOR[0].hex, corSugerida(emptySet()))
    }

    @Test
    fun `cor de outro turno leva pontinho mas a escolhida nao`() {
        val usada = CORES_DO_EDITOR[5].hex
        val escolhida = CORES_DO_EDITOR[6].hex
        val livres = setOf(usada)

        assertTrue(mostraPontinho(usada, livres, corSelecionada = escolhida))
        // Escolher uma cor que outro turno usa: fica o contorno e o aviso discreto, sem pontinho.
        assertFalse(mostraPontinho(usada, livres, corSelecionada = usada))
        assertFalse(mostraPontinho(escolhida, livres, corSelecionada = escolhida))
    }

    @Test
    fun `cor fora da paleta nao tem nome nem entra na sugestao`() {
        val foraDaPaleta = 0xFF00FF00L

        assertNull(nomeDaCor(foraDaPaleta))
        assertFalse(foraDaPaleta in PALETA_CORES)
        // Ocupar uma cor que já não se oferece não gasta nenhuma das 24.
        assertEquals(CORES_DO_EDITOR[0].hex, corSugerida(setOf(foraDaPaleta)))
        // Mas continua a poder ser desenhada (bolinha extra) e a levar pontinho se outro turno a usa.
        assertTrue(mostraPontinho(foraDaPaleta, setOf(foraDaPaleta), corSelecionada = CORES_DO_EDITOR[0].hex))
    }
}
