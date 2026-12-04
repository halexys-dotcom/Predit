package pt.haconnect.predit.ui.horario

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.calc.NaturezaRubrica

/**
 * A regra do cartão de totais num mês por conferir (v2.6, fase 3, ronda 3), fixada em JUnit.
 *
 * O caso que a originou: Dezembro de 2026, sem recibo gravado, mostrava "Líquido real" igual ao
 * estimado — porque o real de cada linha nasce preenchido com o estimado. As quatro situações que
 * interessam, tal como o utilizador as vê:
 * - mês novo, ninguém tocou em nada → "—" e "por conferir";
 * - mês novo com um real escrito (ou importado do PDF) → mostra o líquido real;
 * - mês já gravado → como sempre esteve (mostra, desde que haja reais);
 * - mês gravado sem nenhum real — o caso que [temValorReal] continua a apanhar.
 *
 * [mostrarLiquidoReal] recebe o sinal já decidido (`realIntroduzido`) em vez de olhar para o
 * `_edicoes` do ViewModel: é o que a deixa ser pura e testável sem base de dados.
 */
class LiquidoRealDoCartaoTest {

    /**
     * Dezembro de 2026 como estava: sem recibo gravado, nenhuma edição. As linhas trazem o real
     * preenchido por omissão com o estimado — e é isso que não pode chegar ao cartão.
     */
    @Test
    fun `mes novo sem alteracoes fica por conferir`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 11_379_800L),
            conferencia("D01", estimado = 1_251_778L, real = 1_251_778L)
        )

        assertFalse(
            mostrarLiquidoReal(linhas, guardado = false, realIntroduzido = false)
        )
    }

    /** Basta um campo real escrito para a conferência ter começado. */
    @Test
    fun `mes novo com um real escrito mostra o liquido real`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 11_000_000L),
            conferencia("D01", estimado = 1_251_778L, real = 1_251_778L)
        )

        assertTrue(
            mostrarLiquidoReal(linhas, guardado = false, realIntroduzido = true)
        )
    }

    /**
     * PDF importado num mês ainda por gravar: a importação escreve uma edição por rubrica, por isso
     * `realIntroduzido` é verdadeiro e o líquido real aparece — ainda sem "Guardar".
     */
    @Test
    fun `mes novo com o pdf importado mostra o liquido real`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 11_384_550L),
            conferencia("D01", estimado = 1_251_778L, real = 1_252_300L)
        )

        assertTrue(
            mostrarLiquidoReal(linhas, guardado = false, realIntroduzido = true)
        )
    }

    /** Novembro de 2026 (gravado): o cartão mostra o real como hoje, mesmo sem edições em memória. */
    @Test
    fun `mes guardado mostra o liquido real`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 11_379_800L, real = 11_379_800L),
            conferencia("D01", estimado = 1_251_778L, real = 1_251_778L)
        )

        assertTrue(
            mostrarLiquidoReal(linhas, guardado = true, realIntroduzido = false)
        )
    }

    /** Um mês gravado em que todos os reais ficaram a 0,00 continua em "por conferir" (como hoje). */
    @Test
    fun `mes guardado sem nenhum real continua por conferir`() {
        val linhas = listOf(
            conferencia("VENC", estimado = 0L, real = 0L),
            conferencia("D01", estimado = 0L, real = 0L)
        )

        assertFalse(
            mostrarLiquidoReal(linhas, guardado = true, realIntroduzido = false)
        )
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
