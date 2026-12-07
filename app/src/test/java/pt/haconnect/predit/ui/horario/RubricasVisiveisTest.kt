package pt.haconnect.predit.ui.horario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.calc.NaturezaRubrica

/**
 * O segundo filtro do ecrã do recibo (v2.6, fase 3), fixado em JUnit. Regras, todas de desenho:
 * - fica visível a rubrica com valor — estimado diferente de zero ou real já escrito;
 * - fica visível a rubrica que o utilizador pediu nesta visita, mesmo a 0,00 — é assim que se
 *   escreve um valor numa linha que nasce a zero;
 * - as outras ficam na lista das escondidas, pela ordem do catálogo, sem se perderem;
 * - "com valor real" é coisa diferente de "com valor": o cartão de totais só mostra o líquido real
 *   quando algum campo foi preenchido, e o estimado não conta.
 *
 * [linhasVisiveis] não entra nestes testes: as duas funções são independentes de propósito, e a
 * do mês tem o seu `LinhasVisiveisTest`.
 */
class RubricasVisiveisTest {

    /** Num mês por conferir só o VENC tem estimado; o resto está a 0,00 e recolhe às escondidas. */
    @Test
    fun `mes sem recibo mostra so as linhas com estimado`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("HNOT", estimado = 0L, real = 0L),
            conferencia("D04", estimado = 0L, real = 0L)
        )

        val separadas = separarRubricas(linhas)

        assertEquals(listOf("VENC"), separadas.comValor.map { it.codigo })
        assertEquals(listOf("HNOT", "D04"), separadas.escondidas.map { it.codigo })
    }

    /** Um estimado diferente de zero chega para a linha aparecer, mesmo com o real por preencher. */
    @Test
    fun `so com estimados as linhas aparecem`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("D01", estimado = 1_251_778L, real = 0L),
            conferencia("D02", estimado = 490_000L, real = 0L)
        )

        val separadas = separarRubricas(linhas)

        assertEquals(listOf("VENC", "D01", "D02"), separadas.comValor.map { it.codigo })
        assertTrue(separadas.escondidas.isEmpty())
    }

    /**
     * Um valor escrito à mão (ou vindo do PDF) mostra a linha mesmo quando o estimador não previa
     * nada: o complemento de baixa é o caso real — não se estima, só existe quando o recibo o traz.
     */
    @Test
    fun `real preenchido mostra a linha que o estimado nao previa`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("COMP_BAIXA", estimado = 0L, real = 286_410L)
        )

        val separadas = separarRubricas(linhas)

        assertEquals(listOf("VENC", "COMP_BAIXA"), separadas.comValor.map { it.codigo })
        assertTrue(separadas.escondidas.isEmpty())
    }

    /** O utilizador pediu-a nesta visita: aparece a 0,00 e ganha campo onde escrever. */
    @Test
    fun `rubrica adicionada aparece mesmo a zero`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("HNOT", estimado = 0L, real = 0L),
            conferencia("D04", estimado = 0L, real = 0L)
        )

        val separadas = separarRubricas(linhas, adicionadas = setOf("HNOT"))

        assertEquals(listOf("VENC", "HNOT"), separadas.comValor.map { it.codigo })
        assertEquals(listOf("D04"), separadas.escondidas.map { it.codigo })
    }

    /** A mesma linha que estava escondida passa a visível assim que recebe valor. */
    @Test
    fun `escondida que recebe valor passa a visivel`() {
        val antes = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("HNOT", estimado = 0L, real = 0L)
        )
        val depois = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("HNOT", estimado = 0L, real = 66_795L)
        )

        assertEquals(
            listOf("HNOT"),
            separarRubricas(antes).escondidas.map { it.codigo }
        )
        assertEquals(
            listOf("VENC", "HNOT"),
            separarRubricas(depois).comValor.map { it.codigo }
        )
        assertTrue(separarRubricas(depois).escondidas.isEmpty())
    }

    /** As duas listas saem pela ordem em que as linhas vieram — a do catálogo. */
    @Test
    fun `a ordem do catalogo mantem-se nas duas listas`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("HNOT", estimado = 0L, real = 0L),
            conferencia("D01", estimado = 1_251_778L, real = 0L),
            conferencia("D04", estimado = 0L, real = 0L),
            conferencia("SUP_ALIM", estimado = 600_000L, real = 0L)
        )

        val separadas = separarRubricas(linhas, adicionadas = setOf("D04"))

        assertEquals(
            listOf("VENC", "D01", "D04", "SUP_ALIM"),
            separadas.comValor.map { it.codigo }
        )
        assertEquals(listOf("HNOT"), separadas.escondidas.map { it.codigo })
    }

    /** Sem linhas (a carregar, ou um mês sem catálogo) não há nada para desenhar. */
    @Test
    fun `sem linhas devolve duas listas vazias`() {
        val separadas = separarRubricas(emptyList())

        assertTrue(separadas.comValor.isEmpty())
        assertTrue(separadas.escondidas.isEmpty())
    }

    /**
     * 3.0.1-B: num mês sem tabela salarial o estimado é 0,00 em todas as rubricas, por isso o
     * segundo filtro esconderia o catálogo inteiro — e é nesse mês que ele tem de estar à vista
     * para se escrever (ou importar) o real.
     */
    @Test
    fun `mes sem tabela salarial mostra o catalogo todo`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 0L, real = 0L),
            conferencia("HNOT", estimado = 0L, real = 0L),
            conferencia("D01", estimado = 0L, real = 0L)
        )

        val separadas = rubricasDoEcra(linhas, semTabelaSalarial = true)

        assertEquals(listOf("VENC", "HNOT", "D01"), separadas.comValor.map { it.codigo })
        // Sem escondidas não há "+ Adicionar rubrica": não falta nada no ecrã.
        assertTrue(separadas.escondidas.isEmpty())
        // E o mesmo mês num ecrã normal volta a esconder o que está a 0,00.
        assertEquals(3, separarRubricas(linhas).escondidas.size)
    }

    /**
     * O cartão de totais: com todos os reais a zero o líquido real não se mostra (seria um 0,00 €
     * sem significado), mesmo que o estimado tenha valores.
     */
    @Test
    fun `temValorReal e falso enquanto ninguem conferiu`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("D01", estimado = 1_251_778L, real = 0L)
        )

        assertFalse(temValorReal(linhas))
        assertFalse(temValorReal(emptyList()))
    }

    /** Basta um campo preenchido — e um desconto escrito é um valor, não um "nada". */
    @Test
    fun `temValorReal e verdadeiro com um campo preenchido`() {
        val abono = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 11_379_800L),
            conferencia("D01", estimado = 1_251_778L, real = 0L)
        )
        val desconto = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 0L),
            conferencia("D01", estimado = 1_251_778L, real = 1_251_778L)
        )

        assertTrue(temValorReal(abono))
        assertTrue(temValorReal(desconto))
    }

    private fun conferencia(
        codigo: String,
        estimado: Long,
        real: Long = estimado
    ) = LinhaConferencia(
        rubricaId = codigo.hashCode().toLong(),
        codigo = codigo,
        nome = codigo,
        natureza = if (codigo.startsWith("D")) NaturezaRubrica.DESCONTO else NaturezaRubrica.ABONO,
        ordem = 0,
        ativaConferencia = true,
        valorEstimado = estimado,
        valorReal = real,
        textoRealEditavel = ""
    )
}
