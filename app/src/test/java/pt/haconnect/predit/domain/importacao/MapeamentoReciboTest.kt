package pt.haconnect.predit.domain.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.haconnect.predit.domain.calc.NaturezaRubrica

/**
 * Ponte entre os códigos que vêm no PDF e as rubricas do catálogo.
 *
 * A 3.0.1-B acrescentou o `H21` dos recibos ICTS de 2024 — "H21 FERIADO 100% (8,00 H.)", com
 * Importância (ex.: 47,20 €). É o dia feriado trabalhado, pago ao valor/hora: vai para `DESC_FER`,
 * que é uma rubrica de abono (HORAS). Sem esta linha o código caía em "desconhecido", a importação
 * pedia mapeamento e o valor só entrava se o utilizador o mandasse para alguma rubrica.
 */
class MapeamentoReciboTest {

    @Test
    fun `H21 e o dia feriado trabalhado`() {
        val mapeada = mapearCodigoRecibo("H21")

        assertEquals("DESC_FER", mapeada.codigoInterno)
        assertEquals(NaturezaRubrica.ABONO, mapeada.natureza)
        assertEquals(OrigemMapeamento.HARDCODED, mapeada.origem)
        assertNull(mapeada.aviso)
    }

    /** O código vem do PDF em maiúsculas com espaços à volta: normaliza-se antes de procurar. */
    @Test
    fun `H21 normaliza espacos e minusculas`() {
        assertEquals("DESC_FER", mapearCodigoRecibo(" h21 ").codigoInterno)
    }

    /** A área envolvente não mudou: os códigos que já estavam no mapa continuam iguais. */
    @Test
    fun `os codigos de sempre continuam mapeados`() {
        assertEquals("VENC", mapearCodigoRecibo("R01").codigoInterno)
        assertEquals("SUP_ALIM", mapearCodigoRecibo("SAC").codigoInterno)
        assertEquals("FERIAS", mapearCodigoRecibo("R97").codigoInterno)
        assertEquals(NaturezaRubrica.DESCONTO, mapearCodigoRecibo("D05").natureza)
    }

    /**
     * E um código que ninguém conhece continua a pedir mapeamento — o `H21` entrou no mapa, não
     * abriu a porta a todos.
     */
    @Test
    fun `um codigo desconhecido continua a pedir mapeamento`() {
        val mapeada = mapearCodigoRecibo("Z99")

        assertNull(mapeada.codigoInterno)
        assertEquals(OrigemMapeamento.DESCONHECIDO, mapeada.origem)
    }
}
