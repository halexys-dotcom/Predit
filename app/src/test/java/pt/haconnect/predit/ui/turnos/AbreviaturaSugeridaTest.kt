package pt.haconnect.predit.ui.turnos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A sugestão de abreviatura do editor de turnos (v2.6, fase 4), fixada em JUnit. Regras:
 * - "turno", "de", "da", "do", "dos" e "das" não contam para a abreviatura;
 * - a primeira palavra que sobra é a abreviatura, cortada nas 6 letras;
 * - os acentos ficam como estão escritos, só a inicial muda de caixa;
 * - um nome só com palavras ignoradas (ou vazio) não inventa abreviatura: devolve "".
 *
 * O que esta função *não* decide: se a sugestão ainda pode escrever no campo. Isso é do editor
 * (`abreviaturaTocada`), que a desliga à primeira letra escrita e que a desliga de origem quando o
 * turno já existe — um turno gravado nunca perde a abreviatura que tem.
 */
class AbreviaturaSugeridaTest {

    @Test
    fun `turno da tarde fica Tarde`() {
        assertEquals("Tarde", abreviaturaSugerida("Turno da tarde"))
    }

    @Test
    fun `ignora as preposicoes do nome`() {
        assertEquals("Fim", abreviaturaSugerida("Fim de semana"))
        assertEquals("Extra", abreviaturaSugerida("turno do extra"))
        assertEquals("Noites", abreviaturaSugerida("Turno das noites"))
    }

    @Test
    fun `corta nas seis letras`() {
        assertEquals("Noite", abreviaturaSugerida("Turno da noite"))
        assertEquals("Admini", abreviaturaSugerida("Turno administrativo"))
        assertTrue(abreviaturaSugerida("Administrativo").length == MAX_ABREVIATURA)
    }

    @Test
    fun `acentos ficam como estao`() {
        assertEquals("Manhã", abreviaturaSugerida("Turno da manhã"))
        assertEquals("Coraçã", abreviaturaSugerida("Turno de coração"))
        assertEquals("Ápice", abreviaturaSugerida("ápice"))
    }

    @Test
    fun `so a inicial muda de caixa`() {
        assertEquals("TARDE", abreviaturaSugerida("TARDE"))
        assertEquals("Tarde", abreviaturaSugerida("tarde"))
    }

    @Test
    fun `nome so com palavras ignoradas nao inventa abreviatura`() {
        assertEquals("", abreviaturaSugerida("Turno"))
        assertEquals("", abreviaturaSugerida("Turno das"))
        assertEquals("", abreviaturaSugerida("turno da de"))
        assertEquals("", abreviaturaSugerida("DE"))
    }

    @Test
    fun `nome vazio ou so espacos nao da abreviatura`() {
        assertEquals("", abreviaturaSugerida(""))
        assertEquals("", abreviaturaSugerida("   "))
        assertEquals("", abreviaturaSugerida("\t \n"))
    }

    @Test
    fun `espacos a mais entre palavras nao atrapalham`() {
        assertEquals("Manhã", abreviaturaSugerida("  Turno   da    manhã  "))
    }

    @Test
    fun `nome de uma so palavra serve de abreviatura`() {
        assertEquals("Folga", abreviaturaSugerida("Folga"))
    }
}
