package pt.haconnect.predit.domain.calc

import java.time.LocalDate
import java.time.YearMonth

/**
 * Feriados nacionais portugueses, fixos e móveis, por ano.
 *
 * Fixos (10): 1 jan, 25 abr, 1 mai, 10 jun, 15 ago, 5 out, 1 nov, 1 dez, 8 dez, 25 dez
 * Móveis (4): Carnaval (Páscoa − 47), Sexta-feira Santa (Páscoa − 2),
 *             Domingo de Páscoa, Corpo de Deus (Páscoa + 60)
 *
 * Domínio puro: epochDay, sem Room nem Android. Os feriados municipais vêm da tabela
 * `municipio` (data/local) e entram por [feriadoMunicipal] — este ficheiro não os conhece.
 */
fun feriadosNacionais(ano: Int): Set<Long> {
    val fixos = listOf(
        LocalDate.of(ano, 1, 1),
        LocalDate.of(ano, 4, 25),
        LocalDate.of(ano, 5, 1),
        LocalDate.of(ano, 6, 10),
        LocalDate.of(ano, 8, 15),
        LocalDate.of(ano, 10, 5),
        LocalDate.of(ano, 11, 1),
        LocalDate.of(ano, 12, 1),
        LocalDate.of(ano, 12, 8),
        LocalDate.of(ano, 12, 25)
    )
    val pascoa = calcularPascoa(ano)
    val moveis = listOf(
        pascoa.minusDays(47),   // Carnaval
        pascoa.minusDays(2),    // Sexta-feira Santa
        pascoa,                 // Domingo de Páscoa
        pascoa.plusDays(60)     // Corpo de Deus
    )
    return (fixos + moveis).map { it.toEpochDay() }.toSet()
}

/**
 * Feriados de todos os anos que [inicio]…[fim] atravessa: os nacionais de cada ano mais o
 * municipal do contrato, quando o município tem um dia fixo.
 *
 * Serve as vistas que desenham um intervalo e não um mês: a grelha da Escala mostra os dias do
 * mês anterior e do seguinte, por isso em dezembro atravessa o fim do ano e o 1 de janeiro tem
 * de vir no conjunto — com os feriados de um ano só, o primeiro dia do ano aparecia na grelha
 * sem o destaque de feriado (e o 31 de dezembro de 2026, na grelha de janeiro, idem).
 *
 * A união é **por ano inteiro**, não recortada ao intervalo: é o que a grelha precisa (pinta o
 * dia se ele estiver no conjunto) e o que o código fazia antes para o ano visível. Com [inicio] e
 * [fim] no mesmo ano devolve exatamente `feriadosNacionais(ano)` mais o municipal.
 *
 * Domínio puro: datas de entrada, epochDay à saída.
 */
fun feriadosParaIntervalo(
    inicio: LocalDate,
    fim: LocalDate,
    municipioFeriadoDia: Int = 0,
    municipioFeriadoMes: Int = 0
): Set<Long> {
    if (fim.isBefore(inicio)) return emptySet()

    return (inicio.year..fim.year).flatMap { ano ->
        feriadosNacionais(ano) +
            listOfNotNull(feriadoMunicipal(ano, municipioFeriadoDia, municipioFeriadoMes))
    }.toSet()
}

/**
 * Cálculo da Páscoa pelo algoritmo de Meeus/Jones/Butcher (Gregoriano).
 */
fun calcularPascoa(ano: Int): LocalDate {
    val a = ano % 19
    val b = ano / 100
    val c = ano % 100
    val d = b / 4
    val e = b % 4
    val f = (b + 8) / 25
    val g = (b - f + 1) / 3
    val h = (19 * a + b - d - g + 15) % 30
    val i = c / 4
    val k = c % 4
    val l = (32 + 2 * e + 2 * i - h - k) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val mes = (h + l - 7 * m + 114) / 31
    val dia = ((h + l - 7 * m + 114) % 31) + 1
    return LocalDate.of(ano, mes, dia)
}

/**
 * Feriado municipal para um ano. Se o município tiver feriado móvel
 * (dia = 0), devolve null — fica para futura extensão.
 */
fun feriadoMunicipal(ano: Int, dia: Int, mes: Int): Long? {
    if (dia <= 0 || mes <= 0) return null
    return try {
        LocalDate.of(ano, mes, dia).toEpochDay()
    } catch (_: Exception) {
        null
    }
}

/**
 * O mês tem pelo menos um feriado? Nacionais (fixos e móveis do ano) mais o municipal, quando o
 * município do contrato tem um dia fixo ([feriadoMunicipal]).
 *
 * Serve ao ecrã do recibo: as rubricas de feriado (`HSUP_DN_FER`, `HSUP_NT_FER`, `DESC_FER`,
 * `ACR_NOT_FER`) só se desenham nos meses com feriado — num mês sem nenhum não há horas de
 * feriado nem descanso trabalhado em feriado, e as linhas ficavam todas a 0,00. Agosto e dezembro
 * trazem sempre feriado (15 ago; 1 e 8 e 25 dez); outubro traz o 5.
 */
fun temFeriadoNoMes(
    anoMes: YearMonth,
    municipioFeriadoDia: Int = 0,
    municipioFeriadoMes: Int = 0
): Boolean {
    val doAno = buildSet {
        addAll(feriadosNacionais(anoMes.year))
        feriadoMunicipal(anoMes.year, municipioFeriadoDia, municipioFeriadoMes)?.let { add(it) }
    }
    return doAno.any { LocalDate.ofEpochDay(it).month == anoMes.month }
}
