package pt.haconnect.predit.ui.turnos

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.calc.TIPO_ESCALA_PDF_MENSAL
import pt.haconnect.predit.domain.calc.TIPO_ESCALA_ROTACAO

/**
 * A regra do separador "Rotações" (v2.6, fase 4), fixada em JUnit: aparece com o contrato em
 * rotação **ou** quando já existe alguma rotação gravada. Só o separador se esconde — o que está
 * gravado fica na BD.
 */
class SeparadorRotacoesTest {

    @Test
    fun `modo rotacao mostra o separador`() {
        assertTrue(mostrarSeparadorRotacoes(TIPO_ESCALA_ROTACAO, temRotacoes = false))
        assertTrue(mostrarSeparadorRotacoes(TIPO_ESCALA_ROTACAO, temRotacoes = true))
    }

    @Test
    fun `modo pdf sem rotacoes gravadas esconde o separador`() {
        assertFalse(mostrarSeparadorRotacoes(TIPO_ESCALA_PDF_MENSAL, temRotacoes = false))
    }

    @Test
    fun `modo pdf com rotacoes gravadas continua a mostrar`() {
        assertTrue(mostrarSeparadorRotacoes(TIPO_ESCALA_PDF_MENSAL, temRotacoes = true))
    }

    @Test
    fun `contrato por preencher conta como rotacao`() {
        assertTrue(mostrarSeparadorRotacoes(null, temRotacoes = false))
    }

    @Test
    fun `um tipo de escala desconhecido nao esconde o separador`() {
        // A coluna é TEXT NOT NULL: um valor estragado não pode tirar o separador a quem tem
        // rotações, e sem rotações vale a mesma regra do contrato por preencher só para ROTACAO.
        assertFalse(mostrarSeparadorRotacoes("OUTRA_COISA", temRotacoes = false))
        assertTrue(mostrarSeparadorRotacoes("OUTRA_COISA", temRotacoes = true))
    }
}
