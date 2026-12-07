package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.LocalDate

/** Ids dos tipos de turno semeados (PreditApplication.garantirTiposTurno): 3 = Férias, 4 = Baixa médica. */
private const val TIPO_FERIAS = 3L
private const val TIPO_BAIXA = 4L

/**
 * A regra dos subsídios de Natal e de férias por **meses** do ano civil (utilizador, 2026-12-07).
 *
 * Os recibos reais da ICTS não contam dias: em 2024, com duas baixas curtas (18/04–30/04 e
 * 31/07–07/08), o subsídio de férias pago em abril e o de Natal pago em novembro vieram pela base
 * inteira, e em 2026, com a baixa longa de 18/07/2025 a 19/05/2026, o Natal veio por 8/12 (758,65 €)
 * e as férias por 16/22 (827,62 €). As baixas curtas são pagas pela empresa e não cortam nada; nas
 * longas, o período da baixa é pago fora do recibo (seguro ou Segurança Social) e a empresa só paga
 * os meses com serviço.
 *
 * As duas contas, sempre com o ano civil inteiro (o mês do pagamento não muda nada):
 *   Natal  = base × meses ÷ 12
 *   férias = base × min(22, 2 × meses) ÷ 22
 *
 * Vencimento base do CCT de 2026 nos testes: 1 137,98 € (11 379 800 em 1/10000 €); o de 2024,
 * 1 022,13 € (10 221 300).
 */
class SubsidioDoAnoTest {

    private val base2026 = 11_379_800L
    private val base2024 = 10_221_300L
    private val admissao = LocalDate.of(2020, 1, 1)
    private val catalogo = listOf(tipoBaixa, tipoFerias)

    private fun baixa(id: Long, de: LocalDate, ate: LocalDate) = Ausencia(
        id = id,
        tipoTurnoId = TIPO_BAIXA,
        dataInicio = de.toEpochDay(),
        dataFim = ate.toEpochDay()
    )

    private fun ferias(id: Long, de: LocalDate, ate: LocalDate) = Ausencia(
        id = id,
        tipoTurnoId = TIPO_FERIAS,
        dataInicio = de.toEpochDay(),
        dataFim = ate.toEpochDay()
    )

    /**
     * Ano inteiro com serviço: os 12 meses dão a base exata nos dois subsídios — o Natal porque
     * 12 ÷ 12 é 1, as férias porque 2 dias × 12 meses batem no teto dos 22.
     */
    @Test
    fun `ano inteiro sem baixa da a base exata nos dois subsidios`() {
        assertEquals(12, mesesComServicoNoAno(admissao, 2026))

        assertEquals(base2026, subsidioNatalDoAno(base2026, admissao, 2026))
        assertEquals(base2026, subsidioFeriasDoAno(base2026, admissao, 2026))
    }

    /**
     * O caso de 2024, ao cêntimo: as baixas de 18 a 30 de abril (13 dias) e de 31 de julho a 7 de
     * agosto (8 dias) são curtas — pagas pela empresa — e não tiram mês nenhum. A base inteira
     * (1 022,13 €) foi o que a empresa pagou nas férias de abril e no Natal de novembro.
     */
    @Test
    fun `o caso de 2024 com duas baixas curtas fica na base inteira`() {
        val curtas = listOf(
            baixa(1, LocalDate.of(2024, 4, 18), LocalDate.of(2024, 4, 30)),
            baixa(2, LocalDate.of(2024, 7, 31), LocalDate.of(2024, 8, 7))
        )

        assertEquals(12, mesesComServicoNoAno(admissao, 2024, curtas, catalogo))
        assertEquals(base2024, subsidioNatalDoAno(base2024, admissao, 2024, curtas, catalogo))
        assertEquals(base2024, subsidioFeriasDoAno(base2024, admissao, 2024, curtas, catalogo))
    }

    /**
     * O caso de 2026, ao cêntimo: a baixa de 18/07/2025 a 19/05/2026 atravessa dois anos e conta
     * inteira (>30 dias). Em 2026 ficam sem serviço janeiro a abril e quase todo o maio; maio conta
     * porque a baixa acaba a 19. Sobram maio a dezembro — 8 meses:
     *   Natal  = 1 137,98 × 8 ÷ 12 = 758,6533 → 758,65 €  (o recibo de novembro)
     *   férias = 1 137,98 × 16 ÷ 22 = 827,6218 → 827,62 €  (o recibo de outubro)
     */
    @Test
    fun `o caso de 2026 com a baixa longa da os oito meses do recibo`() {
        val longa = listOf(
            baixa(3, LocalDate.of(2025, 7, 18), LocalDate.of(2026, 5, 19))
        )

        assertEquals(8, mesesComServicoNoAno(admissao, 2026, longa, catalogo))
        assertEquals(7_586_500L, subsidioNatalDoAno(base2026, admissao, 2026, longa, catalogo))
        assertEquals(8_276_200L, subsidioFeriasDoAno(base2026, admissao, 2026, longa, catalogo))
    }

    /**
     * A mesma baixa longa vista pelo ano em que começou: em 2025 tiram-se agosto a dezembro, e
     * janeiro a julho contam (julho porque a baixa só começa a 18).
     */
    @Test
    fun `a baixa a cavalo de dois anos so tira os meses do ano que se calcula`() {
        val longa = listOf(
            baixa(3, LocalDate.of(2025, 7, 18), LocalDate.of(2026, 5, 19))
        )

        assertEquals(7, mesesComServicoNoAno(admissao, 2025, longa, catalogo))
        // 1 137,98 × 7 ÷ 12 = 663,8216 € → 663,82 €; as férias com 14 dias (2 × 7) dão 724,17 €.
        assertEquals(6_638_200L, subsidioNatalDoAno(base2026, admissao, 2025, longa, catalogo))
        assertEquals(7_241_700L, subsidioFeriasDoAno(base2026, admissao, 2025, longa, catalogo))
    }

    /**
     * A fronteira dos 30 dias: uma baixa de 30 dias nunca conta, a de 31 já é longa e tira o mês
     * inteiro (julho fica sem nenhum dia de serviço).
     */
    @Test
    fun `trinta dias de baixa nao contam e trinta e um ja contam`() {
        val trinta = listOf(baixa(4, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 30)))
        val trintaEUm = listOf(baixa(5, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31)))

        assertEquals(12, mesesComServicoNoAno(admissao, 2026, trinta, catalogo))
        assertEquals(11, mesesComServicoNoAno(admissao, 2026, trintaEUm, catalogo))
        // 11 meses × 1 137,98 ÷ 12 = 1 043,1483 € → 1 043,15 €.
        assertEquals(10_431_500L, subsidioNatalDoAno(base2026, admissao, 2026, trintaEUm, catalogo))
    }

    /**
     * Baixas seguidas juntam-se num só período: `fim + 1` = início da seguinte conta como seguido.
     * Duas de 20 dias (1 a 20 de março, 21 de março a 9 de abril) são um período de 40 dias — longo
     * —, e março fica sem serviço; abril conta a partir do dia 10.
     */
    @Test
    fun `baixas seguidas juntam-se num so periodo`() {
        val seguidas = listOf(
            baixa(6, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 20)),
            baixa(7, LocalDate.of(2026, 3, 21), LocalDate.of(2026, 4, 9))
        )

        assertEquals(11, mesesComServicoNoAno(admissao, 2026, seguidas, catalogo))
        assertEquals(10_431_500L, subsidioNatalDoAno(base2026, admissao, 2026, seguidas, catalogo))

        // O mesmo par com um dia de folga pelo meio (o 21) são duas baixas curtas: nada se perde.
        val comFolga = listOf(
            baixa(6, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 20)),
            baixa(7, LocalDate.of(2026, 3, 22), LocalDate.of(2026, 4, 9))
        )
        assertEquals(12, mesesComServicoNoAno(admissao, 2026, comFolga, catalogo))
        assertEquals(base2026, subsidioNatalDoAno(base2026, admissao, 2026, comFolga, catalogo))
    }

    /**
     * Baixas sobrepostas também são um só período: 1 a 20 de março e 10 a 31 de março somam 1 a 31
     * de março — 31 dias, longa —, e março inteiro deixa de contar.
     */
    @Test
    fun `baixas sobrepostas juntam-se e passam a ser longas`() {
        val sobrepostas = listOf(
            baixa(8, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 20)),
            baixa(9, LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 31))
        )

        assertEquals(11, mesesComServicoNoAno(admissao, 2026, sobrepostas, catalogo))
        assertEquals(10_431_500L, subsidioNatalDoAno(base2026, admissao, 2026, sobrepostas, catalogo))
    }

    /**
     * Um ano inteiro de baixa longa não deixa nenhum mês com serviço: os dois subsídios ficam a
     * zero (o seguro ou a Segurança Social pagam esse período fora do recibo).
     */
    @Test
    fun `um ano inteiro de baixa longa da zero`() {
        val todoOAno = listOf(baixa(10, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))

        assertEquals(0, mesesComServicoNoAno(admissao, 2026, todoOAno, catalogo))
        assertEquals(0L, subsidioNatalDoAno(base2026, admissao, 2026, todoOAno, catalogo))
        assertEquals(0L, subsidioFeriasDoAno(base2026, admissao, 2026, todoOAno, catalogo))
    }

    /**
     * O mês da admissão conta se tiver um dia de serviço: admitido a 20 de julho são 6 meses
     * (julho a dezembro). E uma admissão posterior ao ano não dá direito a nada.
     */
    @Test
    fun `o mes da admissao conta e a admissao depois do ano da zero`() {
        val aMeioDoAno = LocalDate.of(2026, 7, 20)

        assertEquals(6, mesesComServicoNoAno(aMeioDoAno, 2026))
        // 1 137,98 × 6 ÷ 12 = 568,99 €; as férias com 12 dias: 1 137,98 × 12 ÷ 22 = 620,7164 €.
        assertEquals(5_689_900L, subsidioNatalDoAno(base2026, aMeioDoAno, 2026))
        assertEquals(6_207_200L, subsidioFeriasDoAno(base2026, aMeioDoAno, 2026))

        val aindaNaoEntrou = LocalDate.of(2027, 1, 1)
        assertEquals(0, mesesComServicoNoAno(aindaNaoEntrou, 2026))
        assertEquals(0L, subsidioNatalDoAno(base2026, aindaNaoEntrou, 2026))
        assertEquals(0L, subsidioFeriasDoAno(base2026, aindaNaoEntrou, 2026))
    }

    /**
     * As férias são tempo de serviço pago — é assim que o VENC as trata — e nunca são baixa: um ano
     * inteiro de férias marcadas não corta um cêntimo aos subsídios.
     */
    @Test
    fun `ferias marcadas nao sao baixa`() {
        val feriasTodoOAno = listOf(ferias(11, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))

        assertEquals(12, mesesComServicoNoAno(admissao, 2026, feriasTodoOAno, catalogo))
        assertEquals(base2026, subsidioNatalDoAno(base2026, admissao, 2026, feriasTodoOAno, catalogo))
    }

    /**
     * Sem catálogo de tipos não se sabe o que é uma baixa, e não se corta nada: o subsídio fica
     * pela base inteira (melhor manter do que cortar por um id desconhecido).
     */
    @Test
    fun `sem catalogo de tipos nao ha baixa longa`() {
        val longa = listOf(baixa(12, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))

        assertEquals(12, mesesComServicoNoAno(admissao, 2026, longa, tiposTurno = emptyList()))
        assertEquals(base2026, subsidioNatalDoAno(base2026, admissao, 2026, longa))
    }

    /**
     * O teto das férias: 3 meses são 6 dias (base × 6 ÷ 22 = 310,3582 € → 310,36 € ao cêntimo) e
     * 12 meses são 22 dias, nunca 24.
     */
    @Test
    fun `as ferias valem dois dias por mes ate ao teto de vinte e dois`() {
        val admitidoEmOutubro = LocalDate.of(2026, 10, 1)

        assertEquals(3, mesesComServicoNoAno(admitidoEmOutubro, 2026))
        assertEquals(3_103_600L, subsidioFeriasDoAno(base2026, admitidoEmOutubro, 2026))
        // O Natal com 3 meses: 1 137,98 × 3 ÷ 12 = 284,4950 € → 284,50 € ao cêntimo.
        assertEquals(2_845_000L, subsidioNatalDoAno(base2026, admitidoEmOutubro, 2026))
    }
}

/** Catálogo mínimo: os ids semeados da baixa médica e das férias. */
private val tipoBaixa = TipoTurno(
    id = TIPO_BAIXA,
    nome = "Baixa medica",
    abreviatura = "BM",
    cor = 0xFFF44336L,
    inicioMin = 0,
    fimMin = 0,
    pausaMin = 0,
    categoria = CategoriaTurno.BAIXA,
    ativo = true
)

private val tipoFerias = TipoTurno(
    id = TIPO_FERIAS,
    nome = "Ferias",
    abreviatura = "FER",
    cor = 0xFF2196F3L,
    inicioMin = 0,
    fimMin = 0,
    pausaMin = 0,
    categoria = CategoriaTurno.FERIAS,
    ativo = true
)
