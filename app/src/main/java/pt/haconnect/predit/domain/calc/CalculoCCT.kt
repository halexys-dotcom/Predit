package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno
import pt.haconnect.predit.domain.model.dividirArredondando
import java.time.LocalDate

/**
 * Motor de cálculo do CCT. Funções puras — sem Android, sem Room.
 * Todos os valores estão em unidades de 1/10000 € (ver domain/model/Dinheiro.kt).
 *
 * Regra: multiplicar antes de dividir e arredondar só no fim, com
 * [dividirArredondando]. 65 653 × 35 ÷ 16 = 143 615,9375 → 143 616 (14,36 €),
 * e nunca 14,37 €.
 */
data class ContextoCalculo(
    val vencimentoBaseMil: Int,
    val horarioSemanalH: Int,
    val janelaNoturna: Pair<Int, Int>,   // de janelaNoturna() em Contrato.kt
    val diasUteisMes: Int,               // de DiaReal / calendário
    val numDependentes: Int              // do contrato
)

/**
 * Valor/hora em unidades de 1/10000 EUR, arredondado ao centimo para bater com o recibo:
 *   (vencimentoBaseMil x 12) / (52 x horarioSemanalH), arredondado aos 100 unidades.
 *
 * 2026, 40h: 65 700 (6,57 EUR/h). O recibo da empresa imprime 6,57.
 * 2025, 40h: 62 100 (6,21 EUR/h).
 */
fun valorHoraMil(ctx: ContextoCalculo): Int {
    require(0 < ctx.horarioSemanalH) { "horarioSemanalH tem de ser positivo" }
    val numerador = ctx.vencimentoBaseMil.toLong() * 12L
    val denominador = 52L * ctx.horarioSemanalH
    return dividirArredondando(numerador, denominador * 100L).toInt() * 100
}

/** Valor/dia de 8h em unidades de 1/10000 EUR: 65 700 x 8 = 525 600 (52,56 EUR). */
fun valorDiaMil(ctx: ContextoCalculo): Int = valorHoraMil(ctx) * 8

/** Valor/minuto em unidades de 1/10000 EUR: valor/hora / 60 (65 700 / 60 = 1 095). */
fun valorMinutoMil(ctx: ContextoCalculo): Int =
    dividirArredondando(valorHoraMil(ctx).toLong(), 60L).toInt()

/**
 * Multiplicadores da CCT (handover, secção 4), em fracções exatas — nunca Double:
 * 1,25 = 5/4 · 1,5 = 3/2 · 2,1875 = 35/16 · 3 = 3/1 · 4,375 = 35/8 · 4,5 = 9/2 · 5,25 = 21/4.
 *
 * Duas leituras, e é preciso não as trocar:
 *  - as SUP_* pagam a hora por inteiro (a hora extra não está no vencimento mensal, que já
 *    paga as horas normais do contrato), por isso o multiplicador é o total da CCT;
 *  - [NOTURNA_ACRESCIMO] é só o acréscimo sobre a hora normal (0,25 = 1/4): a hora noturna
 *    é uma hora da jornada, essa já está paga no VENC, e a empresa só soma os 25% — é o que
 *    o recibo ICTS confirma ("H01 Horas nocturnas 25% — 1,64 €/h").
 */
enum class TipoHora(val multiplicadorNumerador: Int, val multiplicadorDenominador: Int) {
    NORMAL(1, 1),                    // 1.0
    NOTURNA_ACRESCIMO(1, 4),         // 0.25 (acréscimo: 1,64 €/h em 2026)
    SUP_DIURNO_NORMAL(3, 2),         // 1.5
    SUP_NOTURNO_NORMAL(35, 16),      // 2.1875
    SUP_DIURNO_FERIADO(3, 1),        // 3.0
    SUP_NOTURNO_FERIADO(35, 8),      // 4.375
    SUP_DIURNO_DESCANSO(9, 2),       // 4.5
    SUP_NOTURNO_DESCANSO(21, 4)      // 5.25
}

/**
 * Valor de uma hora do tipo indicado, em unidades de 1/10000 €.
 *
 * Exemplo do handover (sup. noturno em dia normal, 2026):
 *   65 653 × 35 ÷ 16 = 2 297 855 ÷ 16 = 143 615,9375 → 143 616 → 14,36 €
 */
fun valorHoraTipo(ctx: ContextoCalculo, tipo: TipoHora): Int {
    val numerador = valorHoraMil(ctx).toLong() * tipo.multiplicadorNumerador
    return dividirArredondando(numerador, tipo.multiplicadorDenominador.toLong()).toInt()
}

/** Meses de um ano civil. */
private const val MESES_DO_ANO = 12

/** Uma baixa só tira meses ao subsídio quando passa disto: mais de 30 dias (regra 2026-12-07). */
private const val DIAS_BAIXA_LONGA = 30

/** Base do subsídio de férias: 22 dias, o mesmo teto do subsídio de função (13a). */
private const val DIAS_BASE_FERIAS = 22

/** Cada mês de serviço vale 2 dias de férias, até aos 22 do teto. */
private const val DIAS_FERIAS_POR_MES = 2

/**
 * Meses do ano civil (janeiro a dezembro) em que houve **serviço** — a base dos dois subsídios.
 *
 * Regra do utilizador (2026-12-07), e o porquê: os recibos reais da ICTS não contam dias. Em 2024,
 * com duas baixas curtas (18/04–30/04 e 31/07–07/08), o subsídio de férias pago em abril e o de
 * Natal pago em novembro vieram pela **base inteira** — as baixas curtas são pagas pela empresa e
 * não cortam nada. Em 2026, com a baixa longa de 18/07/2025 a 19/05/2026, o Natal veio por 8/12 e
 * as férias por 16/22 (= 2 dias × 8 meses): só os meses com serviço contam.
 *
 * Um mês conta quando tem **pelo menos um dia depois da admissão fora de uma baixa longa**. O mês
 * da admissão, o do início e o do fim da baixa contam se tiverem esse dia — maio de 2026 conta
 * porque a baixa acabou a 19.
 *
 * Baixa longa ([baixasLongas]) é um período contínuo de dias de BAIXA com **mais de 30 dias**:
 * ausências seguidas ou sobrepostas juntam-se num só período (fim + 1 = início do seguinte conta
 * como seguido), e o comprimento conta-se inteiro, mesmo a cavalo de dois anos. Baixas de 30 dias
 * ou menos nunca contam — e sem catálogo de tipos ([tiposTurno]) também não, porque é o catálogo
 * que diz que uma ausência é baixa (mesma regra de [temFeriasNoMesOuSeguinte]).
 *
 * O ano é sempre o civil inteiro, de janeiro a dezembro: o mês do pagamento não muda o valor.
 */
internal fun mesesComServicoNoAno(
    dataAdmissao: LocalDate,
    ano: Int,
    ausencias: List<Ausencia> = emptyList(),
    tiposTurno: List<TipoTurno> = emptyList()
): Int {
    val baixas = baixasLongas(ausencias, tiposTurno)
    val admissao = dataAdmissao.toEpochDay()
    var meses = 0
    for (mes in 1..MESES_DO_ANO) {
        val primeiroDoMes = LocalDate.of(ano, mes, 1)
        val inicio = maxOf(primeiroDoMes.toEpochDay(), admissao)
        val fim = primeiroDoMes.plusMonths(1).minusDays(1).toEpochDay()
        // Admissão depois do mês (ou no dia seguinte ao último): ainda não há serviço nenhum.
        if (inicio > fim) continue
        if (temDiaForaDeBaixas(inicio, fim, baixas)) meses++
    }
    return meses
}

/**
 * Subsídio de Natal do ano civil, em unidades de 1/10000 € — **um mês de vencimento base** para
 * quem tem os 12 meses, proporcional aos meses com serviço em todos os outros casos:
 *
 *     Natal = base × meses ÷ 12
 *
 * Exemplos com 1 137,98 € de base: ano inteiro sem baixa, 11 379 800 (a base exata, a divisão é
 * exata); a baixa longa de 2026 (janeiro a 19 de maio) deixa 8 meses — maio a dezembro — e dá
 * 758,65 € (11 379 800 × 8 ÷ 12 = 758,6533), o valor do recibo de novembro de 2026.
 *
 * A base é o vencimento base do CCT, mais nada: diuturnidades, subsídio de alimentação e horas
 * extra não entram.
 */
fun subsidioNatalDoAno(
    baseMil: Long,
    dataAdmissao: LocalDate,
    ano: Int,
    ausencias: List<Ausencia> = emptyList(),
    tiposTurno: List<TipoTurno> = emptyList()
): Long = aoCentimo(
    dividirArredondando(
        baseMil * mesesComServicoNoAno(dataAdmissao, ano, ausencias, tiposTurno),
        MESES_DO_ANO.toLong()
    )
)

/**
 * Subsídio de férias do ano civil, em unidades de 1/10000 € — 2 dias por mês com serviço, até ao
 * teto de 22 dias:
 *
 *     férias = base × min(22, 2 × meses) ÷ 22
 *
 * Com os 12 meses o teto de 22 dias é atingido e o subsídio é a base exata (11 379 800 com
 * 1 137,98 €). Com os 8 meses da baixa longa de 2026 são 16 dias: 11 379 800 × 16 ÷ 22 = 827,6218,
 * os 827,62 € do recibo real de outubro de 2026.
 */
fun subsidioFeriasDoAno(
    baseMil: Long,
    dataAdmissao: LocalDate,
    ano: Int,
    ausencias: List<Ausencia> = emptyList(),
    tiposTurno: List<TipoTurno> = emptyList()
): Long {
    val meses = mesesComServicoNoAno(dataAdmissao, ano, ausencias, tiposTurno)
    val dias = minOf(DIAS_BASE_FERIAS.toLong(), DIAS_FERIAS_POR_MES.toLong() * meses)
    return aoCentimo(dividirArredondando(baseMil * dias, DIAS_BASE_FERIAS.toLong()))
}

/**
 * O subsídio é dinheiro que se paga **ao cêntimo** — 758,65 € e não 758,6533 € —, por isso o
 * direito também fecha ao cêntimo: é com esse valor que a estimativa se compara com o que a
 * empresa pagou ([subsidioNatalLiquidado], [subsidioFeriasLiquidado]). Sem isto, os 758,65 € do
 * recibo de novembro de 2026 ficavam 0,0033 € abaixo dos 758,6533 € calculados e dezembro voltava
 * a estimar um resto que ninguém recebe.
 */
private fun aoCentimo(valorMil: Long): Long = dividirArredondando(valorMil, 100L) * 100L

/**
 * O subsídio de férias do ano considera-se **liquidado** quando já foi pago pelo menos metade do
 * direito do ano civil ([subsidioFeriasDoAno]).
 *
 * Regra do utilizador (2026-11-21), e o porquê: o subsídio de férias é um valor **fixo anual**.
 * Quando a empresa o paga (de uma vez, em duas prestações ou em duodécimos) não anda depois a
 * calcular um "direito acumulado" que cresce com os meses para pagar um remanescente — quem
 * recebeu metade ou mais não vai receber mais nada no ano. Sem esta regra, o motor comparava o
 * direito até ao mês visível com o já pago e inventava remanescentes que ninguém vai pagar (o
 * caso real: subsídio pago em julho, férias em outubro, e a linha voltava a aparecer).
 *
 * O limiar é metade do direito do ano, não o valor já pago: quem recebeu 400 € de um subsídio de
 * 1 137,98 € pode estar a receber em duodécimos e ainda tem algo a receber; quem recebeu 827,62 €
 * (o valor que a empresa paga) já fechou o ano. Pagamento a zero nunca liquida — é um ano sem
 * subsídio pago, e o estimador mostra o direito.
 */
fun subsidioFeriasLiquidado(pagoNoAnoMil: Long, direitoAnoMil: Long): Boolean =
    pagoNoAnoMil > 0L && pagoNoAnoMil * 2L >= direitoAnoMil

/**
 * O subsídio de Natal do ano considera-se **liquidado** quando já foi pago e cobre o direito do
 * ano civil ([subsidioNatalDoAno]).
 *
 * Regra do utilizador (2026-12-05), e o porquê: em 2026 o Natal foi pago em **novembro** — a
 * antecipação do Despacho n.º 12523-A/2026, 758,65 € no recibo de novembro — e em dezembro a app
 * voltava a estimá-lo pelo direito do tempo de serviço do ano (689,02 €), como se nada tivesse
 * sido pago. A linha de Natal, a SS e o IRS autónomo do mês ficavam inflacionados com dinheiro que
 * já tinha entrado.
 *
 * Ao contrário das férias ([subsidioFeriasLiquidado], que fecha a **metade** porque a segunda
 * prestação chega no mês seguinte), aqui o limiar é o direito inteiro: o Natal paga-se uma vez por
 * ano — todo ou em duodécimos, que somam o mesmo. Pagamento a zero nunca liquida: é um ano sem
 * subsídio pago e o estimador mostra o direito.
 */
fun subsidioNatalLiquidado(pagoNoAnoMil: Long, direitoAnoMil: Long): Boolean =
    pagoNoAnoMil > 0L && pagoNoAnoMil >= direitoAnoMil

/**
 * O que **falta receber** do subsídio de Natal: o direito do ano menos o que já foi pago nos meses
 * anteriores, nunca abaixo de zero — um pagamento a mais não pode dar um subsídio negativo.
 *
 * Serve a estimativa de dezembro quando o recibo desse mês não traz o Natal
 * ([ContextoEstimativa.natalJaPagoMil]): pago tudo, zero; pago parte, o remanescente; nada pago, o
 * direito inteiro, que é o comportamento anterior a esta regra.
 *
 * Um já pago **negativo** — o estorno de um pagamento lançado a mais num mês anterior — conta como
 * zero (o `pagoEfetivoMil` local): o que falta receber é o direito do ano, nunca `direito + |estorno|`. A
 * soma de `totalJaPagoNoAno` continua sem limite, porque um estorno gravado a negativo é a verdade
 * do que foi pago naquele mês; o clamp fica aqui, no cálculo do Natal: um estorno não é dinheiro
 * que se tenha recebido, logo não pode aumentar o subsídio a receber. As férias ficam como estão —
 * [subsidioFeriasLiquidado] já exige um pago positivo para fechar e a conta delas não usa esta
 * função.
 */
fun natalEmFalta(direitoMil: Long, pagoMil: Long): Long {
    val pagoEfetivoMil = pagoMil.coerceAtLeast(0L)
    return (direitoMil - pagoEfetivoMil).coerceAtLeast(0L)
}

/**
 * Os períodos contínuos de baixa que contam como **baixa longa** — os únicos que tiram meses ao
 * subsídio (regra 2026-12-07). Só a BAIXA ([CategoriaTurno.BAIXA]) entra: as férias são tempo de
 * serviço pago — é assim que o VENC as trata — e as folgas não são ausências registadas.
 *
 * As ausências juntam-se num só período quando se tocam ou se sobrepõem: `fim + 1` = início da
 * seguinte conta como seguido, e uma baixa que atravessa a mudança de ano é medida inteira (é o
 * comprimento do período que decide, não os dias de cada ano). Só ficam os períodos com **mais de
 * 30 dias** — as baixas curtas são pagas pela empresa e não cortam o subsídio.
 *
 * Sem catálogo de tipos não há baixa nenhuma — melhor manter o subsídio do que cortá-lo por um id
 * que não se sabe o que é (mesma regra de [temFeriasNoMesOuSeguinte]).
 */
private fun baixasLongas(
    ausencias: List<Ausencia>,
    tiposTurno: List<TipoTurno>
): List<LongRange> {
    if (ausencias.isEmpty() || tiposTurno.isEmpty()) return emptyList()
    val categoriasPorTipo = tiposTurno.associate { it.id to it.categoria }
    val periodos = ausencias
        .filter { categoriasPorTipo[it.tipoTurnoId] == CategoriaTurno.BAIXA }
        .filter { it.dataFim >= it.dataInicio }
        .sortedBy { it.dataInicio }
    val longas = mutableListOf<LongRange>()
    var inicio = 0L
    var fim = 0L
    var aberta = false
    for (periodo in periodos) {
        if (!aberta) {
            inicio = periodo.dataInicio
            fim = periodo.dataFim
            aberta = true
            continue
        }
        if (periodo.dataInicio <= fim + 1) {
            // Seguida (fim + 1 = início) ou sobreposta: é o mesmo período, e conta inteiro.
            fim = maxOf(fim, periodo.dataFim)
        } else {
            if (fim - inicio >= DIAS_BAIXA_LONGA) longas.add(inicio..fim)
            inicio = periodo.dataInicio
            fim = periodo.dataFim
        }
    }
    if (aberta && fim - inicio >= DIAS_BAIXA_LONGA) longas.add(inicio..fim)
    return longas
}

/**
 * Se o intervalo [inicio]–[fim] (epochDay, inclusive) tem pelo menos um dia **fora** das baixas
 * longas — o dia de serviço que faz o mês contar para o subsídio. As baixas têm de vir ordenadas.
 */
private fun temDiaForaDeBaixas(inicio: Long, fim: Long, baixas: List<LongRange>): Boolean {
    var dia = inicio
    for (baixa in baixas) {
        if (baixa.last < dia) continue
        if (baixa.first > dia) return true
        dia = baixa.last + 1
        if (dia > fim) return false
    }
    return dia <= fim
}

