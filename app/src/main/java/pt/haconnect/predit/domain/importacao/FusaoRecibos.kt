package pt.haconnect.predit.domain.importacao

import pt.haconnect.predit.domain.calc.nomeDoMesPorExtenso
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Como a data de fecho se escreve no aviso da fusão: "31/07/2026". */
private val FORMATO_DATA_FECHO: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Os meses escrevem-se em português de Portugal, como no resto da app. */
private val LOCALE_PT = Locale("pt", "PT")

/**
 * Junta num só recibo todas as folhas do mesmo pagamento — o mesmo mês da mesma empresa.
 *
 * O grupo é (empresa, mês de referência) e **não** o fecho (3.0.1). A ICTS pagou Julho/2026 em
 * duas folhas com fechos diferentes: a do mês (fecho 31/07: 1 100,05 de vencimento, 164,85 de
 * alimentação, os descontos) e a do subsídio de férias (fecho 21/07: 827,62 de R97). O "Total" no
 * fim do PDF — 2 111,75 / 273,16 / líquido 1 838,59 — é a **soma** das duas: é um só pagamento. Com
 * a chave antiga (empresa, mês, fecho) ficavam separadas e o seletor "Encontrei vários recibos no
 * PDF" obrigava a escolher uma: a folha do mês perdia o subsídio de férias, a do subsídio perdia o
 * vencimento, e a app continuava a estimar o subsídio nos meses seguintes, porque nada lhe dizia
 * que já fora pago.
 *
 * Dentro do grupo:
 *
 * 1. As **vias repetidas** saem inteiras, incluindo os totais: uma folha com o mesmo
 *    [ReciboImportado.dataFecho] de outra já aceite e com as mesmas linhas com valor (as que têm
 *    `codigoInterno != null`, comparadas pelo código do recibo, valor e data, pela ordem) é a
 *    segunda via da mesma folha — o "Original" e o "Duplicado" da Fundação. Uma folha **sem**
 *    linhas com valor nunca é cópia: é a continuação de uma lista de ausências longa (Março/2026
 *    são três páginas) ou a segunda metade do recibo, e entra na fusão.
 * 2. O que sobra é uma folha só: as linhas todas, pela ordem do PDF, com a
 *    [LinhaReciboImportada.ordem] renumerada. As informativas (sem `codigoInterno`) repetidas à
 *    letra — mesmo código, descrição, data e valor — entram uma vez. O [ReciboImportado.dataFecho]
 *    é o maior; o vencimento e os dias úteis são os da folha com o maior fecho que traga linhas com
 *    valor (é a do mês, não a do subsídio); o IRS retido é o maior (as folhas do mesmo pagamento
 *    repetem o acumulado do ano) e os totais são a **soma** — a PRIMAVERA só escreve o "Total" na
 *    última folha e as outras vêm a 0. A [ReciboImportado.pagina] é a da primeira folha do grupo.
 * 3. Quando juntou duas ou mais folhas com linhas com valor, o recibo leva o aviso "Juntei 2 folhas
 *    de julho 2026 (fecho 21/07/2026 e 31/07/2026) num só recibo: são o mesmo pagamento." N é o
 *    número de folhas fundidas e as datas são todos os fechos delas, por ordem crescente. As
 *    continuações (sem linhas com valor) não o disparam: não há pagamentos a somar.
 *
 * A lista devolvida continua ordenada pelo fecho ([ReciboImportado.dataFecho]) — é a ordem em que os
 * meses acontecem, e é essa que o seletor de recibos mostra. `sortedBy` é estável, por isso folhas do
 * mesmo fecho mantêm a ordem do PDF. Um recibo sem fecho reconhecível não tem lugar na cronologia: vai
 * para o fim em vez de saltar para a frente, para não parecer o primeiro do PDF.
 *
 * O seletor do ViewModel fica como estava: só aparece quando sobram recibos de meses ou de empresas
 * diferentes — aí a escolha é mesmo do utilizador, e o parser continua a não adivinhar.
 */
internal fun fundirRecibos(recibos: List<ReciboImportado>): List<ReciboImportado> {
    return recibos.groupBy { it.empresaEmissora to it.mesReferencia }
        .flatMap { (_, grupo) ->
            val folhas = semViasRepetidas(grupo)
            if (folhas.size == 1) folhas else listOf(juntar(folhas))
        }
        // 28g: cronológica pelo fecho. `sortedBy` é estável, por isso as folhas do mesmo fecho
        // (suplementos) ficam pela ordem do PDF. O `?: Long.MAX_VALUE` põe no fim os recibos sem
        // fecho legível — sem isto o `null` ordenava à frente de todas as datas.
        .sortedBy { it.dataFecho ?: Long.MAX_VALUE }
}

/**
 * As folhas do grupo sem as vias repetidas (Original + Duplicado).
 *
 * A comparação é contra as folhas **já aceites**, como manda a regra das vias: a terceira cópia cai
 * pela primeira, e uma folha só é cópia de outra com o mesmo fecho e as mesmas linhas com valor.
 */
private fun semViasRepetidas(grupo: List<ReciboImportado>): List<ReciboImportado> {
    val aceites = mutableListOf<ReciboImportado>()
    for (folha in grupo) {
        val linhas = assinatura(folha)
        val repetida = linhas.isNotEmpty() && aceites.any { aceite ->
            aceite.dataFecho == folha.dataFecho && assinatura(aceite) == linhas
        }
        if (!repetida) aceites += folha
    }
    return aceites
}

/**
 * As linhas com valor de uma folha, reduzidas ao que distingue duas folhas: o código do recibo, o
 * valor e a data, pela ordem em que o PDF as traz. Vazia quando a folha só tem linhas informativas
 * (as continuações de Março) — e aí nunca é uma via repetida.
 */
private fun assinatura(recibo: ReciboImportado): List<Triple<String, Long, Long?>> =
    recibo.linhas.filter { it.codigoInterno != null }
        .map { Triple(it.codigoRecibo, it.valor, it.data) }

/**
 * A folha única que representa as [folhas] do mesmo pagamento (ver [fundirRecibos]).
 *
 * Fica com os dados de cabeçalho da primeira e só troca os que dependem do que as folhas trazem: o
 * fecho (o maior), o vencimento e os dias úteis (os da folha com o maior fecho **que tenha linhas com
 * valor**, para não os ir buscar a uma continuação), o IRS retido (o maior) e os totais (a soma).
 */
private fun juntar(folhas: List<ReciboImportado>): ReciboImportado {
    val primeira = folhas.first()
    val comValor = folhas.filter { assinatura(it).isNotEmpty() }
    val doCabecalho = comValor.maxByOrNull { it.dataFecho ?: Long.MIN_VALUE } ?: primeira
    val avisos = folhas.flatMap { it.avisos }.distinct().toMutableList()
    if (comValor.size >= 2) avisos += avisoDaJuncao(folhas)

    return primeira.copy(
        dataFecho = folhas.mapNotNull { it.dataFecho }.maxOrNull(),
        vencimentoBase = doCabecalho.vencimentoBase,
        vencimentoHora = doCabecalho.vencimentoHora,
        numDiasUteis = doCabecalho.numDiasUteis,
        irsRetidoAno = folhas.maxOf { it.irsRetidoAno },
        totalAbonos = folhas.sumOf { it.totalAbonos },
        totalDescontos = folhas.sumOf { it.totalDescontos },
        liquido = folhas.sumOf { it.liquido },
        linhas = linhasFundidas(folhas),
        avisos = avisos,
        codigosDesconhecidos = folhas.flatMap { it.codigosDesconhecidos }.distinct()
    )
}

/**
 * As linhas de todas as folhas, pela ordem do PDF e com a ordem renumerada de 1 a N.
 *
 * As informativas repetidas à letra entram uma vez: a continuação de uma lista de ausências repete
 * o cabeçalho da grelha e as linhas que couberam na página anterior, e o recibo fundido não as
 * mostra duas vezes. As linhas com valor **não** se juntam: duas linhas iguais são dois pagamentos
 * (o R01 do mês e o do suplemento da PSG).
 */
private fun linhasFundidas(folhas: List<ReciboImportado>): List<LinhaReciboImportada> {
    val informativas = mutableSetOf<ChaveInformativa>()
    val resultado = mutableListOf<LinhaReciboImportada>()
    for (folha in folhas) {
        for (linha in folha.linhas) {
            val chave = ChaveInformativa(linha.codigoRecibo, linha.descricao, linha.data, linha.valor)
            if (linha.codigoInterno == null && !informativas.add(chave)) continue
            resultado += linha.copy(ordem = resultado.size + 1)
        }
    }
    return resultado
}

/** O que identifica uma linha informativa para a fusão não a repetir. */
private data class ChaveInformativa(
    val codigoRecibo: String,
    val descricao: String,
    val data: Long?,
    val valor: Long
)

/**
 * "Juntei 2 folhas de julho 2026 (fecho 21/07/2026 e 31/07/2026) num só recibo: são o mesmo
 * pagamento." — o aviso de que o recibo é a soma de várias folhas do mesmo mês.
 */
private fun avisoDaJuncao(folhas: List<ReciboImportado>): String {
    val quando = mesDaJuncao(folhas.first())?.let { " de $it" } ?: ""
    val fechos = folhas.mapNotNull { it.dataFecho }.distinct().sorted()
        .map { LocalDate.ofEpochDay(it).format(FORMATO_DATA_FECHO) }
    val datas = if (fechos.isEmpty()) "" else " (fecho ${fechos.emLista()})"
    return "Juntei ${folhas.size} folhas$quando$datas num só recibo: são o mesmo pagamento."
}

/**
 * O mês do grupo por extenso, em minúsculas como no meio de uma frase: "julho 2026".
 *
 * Sem mês de referência legível usa-se o mês do fecho; sem fecho também não há como dizer de que mês
 * é, e o aviso fica só com as datas.
 */
private fun mesDaJuncao(recibo: ReciboImportado): String? {
    val anoMes = recibo.mesReferencia
        ?: recibo.dataFecho?.let { YearMonth.from(LocalDate.ofEpochDay(it)) }
        ?: return null
    return "${nomeDoMesPorExtenso(anoMes.month).lowercase(LOCALE_PT)} ${anoMes.year}"
}

/** "a e b" · "a, b e c" — a lista escrita como numa frase. */
private fun List<String>.emLista(): String = when (size) {
    0 -> ""
    1 -> first()
    else -> dropLast(1).joinToString(", ") + " e " + last()
}

