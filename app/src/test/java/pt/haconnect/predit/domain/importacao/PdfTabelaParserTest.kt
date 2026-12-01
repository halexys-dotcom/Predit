package pt.haconnect.predit.domain.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * O PDF "Planning individuel" do Planete Online, com o texto que o pdfbox tira do PDF de dezembro
 * de 2026 (nome anonimizado).
 */
class PdfTabelaParserTest {

    private val dezembro = """
        SILVA Joao Pedro
        sem Jour Date Nom Prénom Début vacation Fin vacation Durée Tâche Code absence Remarque
        49
        mardi 01/12/2026 DA SILVA Joao Pedro Off 00:00
        mercredi 02/12/2026 DA SILVA Joao Pedro 12:00 20:00 08:00 LIS CC - ES
        jeudi 03/12/2026 DA SILVA Joao Pedro 11:59 19:59 08:00 LIS CC - ES
        vendredi 04/12/2026 DA SILVA Joao Pedro 12:00 20:00 08:00 LIS CC - ES
        samedi 05/12/2026 DA SILVA Joao Pedro 12:00 20:00 08:00 LIS CC - ES
        dimanche 06/12/2026 DA SILVA Joao Pedro Off 00:00
        50
        lundi 07/12/2026 DA SILVA Joao Pedro Off 00:00
        mardi 08/12/2026 DA SILVA Joao Pedro 13:00 21:00 08:00 LIS P1 - ES
        mercredi 09/12/2026 DA SILVA Joao Pedro 00:00 FFERIAS
        Planning individuel du 01/12/2026 au 31/12/2026
        01/12/2026 17:24:541/2
        sem Jour Date Nom Prénom Début vacation Fin vacation Durée Tâche Code absence Remarque
        51 jeudi 10/12/2026 DA SILVA Joao Pedro 22:00 06:00 08:00 LIS P1 - ES
        Total heures 168.00
        Planning individuel du 01/12/2026 au 31/12/2026
        01/12/2026 17:24:542/2
    """.trimIndent()

    private fun LeituraPortal.dia(data: String) = dias.single { it.data == LocalDate.parse(data) }

    @Test
    fun `a lista vertical antiga nao e esta tabela`() {
        assertNull(lerTabelaPdf("Contrato de trabalho : 176\n01-Julho 13:00 21:00\n02-Julho"))
    }

    @Test
    fun `le uma linha por dia e ignora titulo e rodape`() {
        val leitura = lerTabelaPdf(dezembro)!!

        assertTrue("avisos: ${leitura.avisos}", leitura.avisos.isEmpty())
        assertEquals(10, leitura.dias.size)
        assertEquals(LocalDate.of(2026, 12, 1), leitura.dias.first().data)
        assertEquals(LocalDate.of(2026, 12, 10), leitura.dias.last().data)
    }

    @Test
    fun `turno le inicio fim duracao e tarefa`() {
        val dia = lerTabelaPdf(dezembro)!!.dia("2026-12-03")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(11 * 60 + 59, dia.inicioMin)
        assertEquals(19 * 60 + 59, dia.fimMin)
        assertEquals(8 * 60, dia.duracaoMin)
        // O PDF escreve `LIS CC - ES`; o dia guarda o posto como a página do portal (`CC ES`).
        assertEquals(listOf("CC ES"), dia.postos)
        assertNull(dia.aviso)
    }

    @Test
    fun `Off e folga e FFERIAS e codigo`() {
        val leitura = lerTabelaPdf(dezembro)!!

        assertEquals(TipoDiaPortal.FOLGA, leitura.dia("2026-12-01").tipo)
        assertEquals(TipoDiaPortal.FOLGA, leitura.dia("2026-12-07").tipo)
        val ferias = leitura.dia("2026-12-09")
        assertEquals(TipoDiaPortal.CODIGO, ferias.tipo)
        assertEquals("FFERIAS", ferias.codigo)
    }

    @Test
    fun `numero da semana na mesma linha e turno noturno`() {
        val noite = lerTabelaPdf(dezembro)!!.dia("2026-12-10")

        assertEquals(TipoDiaPortal.TURNO, noite.tipo)
        assertEquals(22 * 60, noite.inicioMin)
        assertEquals(6 * 60, noite.fimMin)
        assertEquals(listOf("P1 ES"), noite.postos)
        assertNull(noite.aviso)
    }

    @Test
    fun `um mes so de folgas nao confunde o Off com o nome`() {
        val texto = """
            mardi 01/12/2026 DA SILVA Joao Off 00:00
            mercredi 02/12/2026 DA SILVA Joao Off 00:00
        """.trimIndent()

        val leitura = lerTabelaPdf(texto)!!
        assertTrue(leitura.dias.all { it.tipo == TipoDiaPortal.FOLGA })
    }

    /**
     * O dia 30/11/2026 do PDF de novembro: a página do Planete Pocket diz `FFERIAS`, mas o PDF sai
     * com a duração (`08:00`) e as colunas `Début`, `Fin` e `Code absence` vazias.
     *
     * Antes este dia era descartado com um aviso e desaparecia da importação. Agora entra na revisão
     * como um código por dizer, para o utilizador responder o que é.
     */
    @Test
    fun `duracao sem horario nem codigo entra como codigo por dizer`() {
        val texto = """
            DA SILVA Joao Pedro
            sem Jour Date Nom Prénom Début vacation Fin vacation Durée Tâche Code absence Remarque
            48
            dimanche 29/11/2026 DA SILVA Joao Pedro 12:00 20:00 08:00 LIS CC - ES
            lundi 30/11/2026 DA SILVA Joao Pedro 08:00
        """.trimIndent()

        val leitura = lerTabelaPdf(texto)!!
        val dia = leitura.dia("2026-11-30")

        assertEquals(TipoDiaPortal.CODIGO, dia.tipo)
        assertEquals(CODIGO_SEM_HORARIO, dia.codigo)
        assertEquals(8 * 60, dia.duracaoMin)
        assertNull(dia.inicioMin)
        assertNull(dia.fimMin)
        // O cartão do dia mostra o que se sabe dele, e não o código interno.
        assertEquals("Sem horário · 08:00", ditoDoPortal(dia))
        assertTrue("o dia entrou na revisão: não vai para os avisos", leitura.avisos.isEmpty())
    }
}
