package pt.haconnect.predit.ui.horario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.haconnect.predit.domain.importacao.AVISO_SEM_DATA_FECHO
import pt.haconnect.predit.domain.importacao.AVISO_SEM_IRS_RETIDO
import pt.haconnect.predit.domain.importacao.ReciboImportado
import java.time.LocalDate
import java.time.YearMonth

/**
 * 2026-12-05: o IRS retido no ano e a data de fecho vêm no cabeçalho do recibo e passam a ser
 * escritos nos campos do mês pela importação.
 *
 * O parser já os lia (`ReciboPdfParser`), mas o ViewModel só aplicava as rubricas: o ecrã ficava
 * com o IRS a 0,00 e a data no fim do mês, e o Hugo tinha de os escrever à mão a cada recibo.
 *
 * A regra é a das rubricas (2026-11-21, "o PDF é a verdade do mês") — reimportar substitui — com
 * duas exceções: o que o recibo **não** trouxe não apaga o campo (o parser avisa, ver
 * [AVISO_SEM_IRS_RETIDO] e [AVISO_SEM_DATA_FECHO]) e a nota, que é do utilizador, fica sempre.
 * Já nos recibos: julho 107,00 · agosto 211,00 · novembro 277,00 acumulados no ano.
 */
class ReciboImportacaoCabecalhoTest {

    private val fechoDeNovembro = LocalDate.of(2026, 11, 30).toEpochDay()

    @Test
    fun `IRS retido de julho - 107,00 e aplicado`() {
        val depois = cabecalhoDaImportacao(recibo(irsRetidoAno = 1_070_000L), CabecalhoEditado())

        assertEquals("107,00", depois.irsRetidoAnoTexto)
    }

    @Test
    fun `IRS retido de agosto - 211,00 e aplicado`() {
        val depois = cabecalhoDaImportacao(recibo(irsRetidoAno = 2_110_000L), CabecalhoEditado())

        assertEquals("211,00", depois.irsRetidoAnoTexto)
    }

    @Test
    fun `IRS retido de novembro - 277,00 e aplicado`() {
        val depois = cabecalhoDaImportacao(recibo(irsRetidoAno = 2_770_000L), CabecalhoEditado())

        assertEquals("277,00", depois.irsRetidoAnoTexto)
    }

    /**
     * Janeiro: o recibo traz mesmo 0,00 acumulado. Só o aviso distingue este 0 de "não lido",
     * portanto sem aviso o campo passa a 0,00 como qualquer outro valor.
     */
    @Test
    fun `IRS retido de 0,00 lido e aplicado`() {
        val depois = cabecalhoDaImportacao(
            recibo(irsRetidoAno = 0L),
            CabecalhoEditado(irsRetidoAnoTexto = "158,00")
        )

        assertEquals("0,00", depois.irsRetidoAnoTexto)
    }

    /** Sem "IRS Retido" legível o 0 do recibo não é um valor: o campo fica como estava. */
    @Test
    fun `sem IRS Retido legivel o campo fica como estava`() {
        val depois = cabecalhoDaImportacao(
            recibo(irsRetidoAno = 0L, avisos = listOf(AVISO_SEM_IRS_RETIDO)),
            CabecalhoEditado(irsRetidoAnoTexto = "158,00")
        )

        assertEquals("158,00", depois.irsRetidoAnoTexto)
    }

    /** E se o campo nunca foi tocado, continua por preencher — não aparece um 0,00 inventado. */
    @Test
    fun `sem IRS Retido legivel e campo por preencher continua vazio`() {
        val depois = cabecalhoDaImportacao(
            recibo(irsRetidoAno = 0L, avisos = listOf(AVISO_SEM_IRS_RETIDO)),
            CabecalhoEditado()
        )

        assertNull(depois.irsRetidoAnoTexto)
    }

    /** A data de fecho do recibo entra no campo no formato do ecrã: dd/mm/aaaa. */
    @Test
    fun `data de fecho do recibo sai em dia-mes-ano`() {
        val depois = cabecalhoDaImportacao(recibo(dataFecho = fechoDeNovembro), CabecalhoEditado())

        assertEquals("30/11/2026", depois.dataFechoTexto)
    }

    /** Recibo sem "Data Fecho" legível: o campo mantém a data que lá está (ou o fim do mês). */
    @Test
    fun `sem data de fecho o campo fica como estava`() {
        val depois = cabecalhoDaImportacao(
            recibo(dataFecho = null, avisos = listOf(AVISO_SEM_DATA_FECHO)),
            CabecalhoEditado(dataFechoTexto = "05/11/2026")
        )

        assertEquals("05/11/2026", depois.dataFechoTexto)
    }

    /**
     * Defensivo: se o aviso vier, manda ele. Uma data derivada (o parser cai no mês do "Período")
     * não pode sobrepor-se ao que o utilizador escreveu.
     */
    @Test
    fun `aviso de data de fecho manda sobre uma data presente`() {
        val depois = cabecalhoDaImportacao(
            recibo(dataFecho = fechoDeNovembro, avisos = listOf(AVISO_SEM_DATA_FECHO)),
            CabecalhoEditado(dataFechoTexto = "05/11/2026")
        )

        assertEquals("05/11/2026", depois.dataFechoTexto)
    }

    /**
     * A nota é do utilizador — o recibo não a tem — e a data editada à mão sobrevive quando o
     * recibo não traz data nenhuma. O IRS, esse, é substituído pelo do recibo.
     */
    @Test
    fun `nota e data escritas a mao sobrevivem a importacao`() {
        val antes = CabecalhoEditado(
            dataFechoTexto = "05/11/2026",
            irsRetidoAnoTexto = "158,00",
            nota = "Recibo conferido"
        )

        val depois = cabecalhoDaImportacao(
            recibo(
                irsRetidoAno = 2_770_000L,
                dataFecho = null,
                avisos = listOf(AVISO_SEM_DATA_FECHO)
            ),
            antes
        )

        assertEquals("Recibo conferido", depois.nota)
        assertEquals("05/11/2026", depois.dataFechoTexto)
        assertEquals("277,00", depois.irsRetidoAnoTexto)
    }

    /**
     * Reimportar o recibo do mês substitui o cabeçalho — tal como as rubricas (2026-11-21). Uma
     * edição feita **depois** da importação vale até à importação seguinte.
     */
    @Test
    fun `reimportar substitui o IRS e a data que estavam no mes`() {
        val antes = CabecalhoEditado(
            dataFechoTexto = "31/10/2026",
            irsRetidoAnoTexto = "250,00",
            nota = "Recibo conferido"
        )

        val depois = cabecalhoDaImportacao(
            recibo(irsRetidoAno = 2_770_000L, dataFecho = fechoDeNovembro),
            antes
        )

        assertEquals("277,00", depois.irsRetidoAnoTexto)
        assertEquals("30/11/2026", depois.dataFechoTexto)
        assertEquals("Recibo conferido", depois.nota)
    }

    /**
     * O recibo mínimo: só os dois campos em causa e os avisos contam para esta regra — as linhas
     * de rubrica não entram (essas vão por `valoresDaImportacao`).
     */
    private fun recibo(
        irsRetidoAno: Long = 0L,
        dataFecho: Long? = fechoDeNovembro,
        avisos: List<String> = emptyList()
    ): ReciboImportado = ReciboImportado(
        pagina = 1,
        empresaEmissora = "PRIMAVERA",
        mesReferencia = YearMonth.of(2026, 11),
        dataFecho = dataFecho,
        vencimentoBase = 0L,
        vencimentoHora = 0L,
        numDiasUteis = null,
        irsRetidoAno = irsRetidoAno,
        totalAbonos = 0L,
        totalDescontos = 0L,
        liquido = 0L,
        linhas = emptyList(),
        avisos = avisos,
        codigosDesconhecidos = emptyList()
    )
}
