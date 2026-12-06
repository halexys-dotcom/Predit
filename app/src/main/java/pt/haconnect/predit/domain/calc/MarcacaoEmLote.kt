package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.Ausencia
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * Lote de dias escolhidos na Escala: o que se grava, o que fica de fora e como se lê.
 *
 * Tudo aqui é função pura sobre epochDay — sem Room, sem Compose — para poder ser testado em
 * JVM. O painel da Escala só mostra o que estas funções devolvem.
 */

/** Troço de dias seguidos: uma única ausência, de [dataInicio] a [dataFim] (inclusive). */
data class Troco(val dataInicio: Long, val dataFim: Long)

/**
 * Agrupa os dias escolhidos em troços de dias seguidos (calendário, não dias úteis: sábado e
 * domingo entre dois dias de trabalho fazem parte do mesmo troço).
 *
 * Cada troço vira **uma** ausência — é a mesma forma que o editor antigo grava (dataInicio…
 * dataFim) e é o que faz umas férias de duas semanas aparecerem como um registo na lista de
 * Ausências, não catorze.
 */
fun trocosSeguidos(epochDays: Collection<Long>): List<Troco> {
    if (epochDays.isEmpty()) return emptyList()

    val ordenados = epochDays.toSortedSet().toList()
    val trocos = mutableListOf<Troco>()
    var inicio = ordenados.first()
    var anterior = inicio

    for (dia in ordenados.drop(1)) {
        if (dia == anterior + 1) {
            anterior = dia
            continue
        }
        trocos.add(Troco(inicio, anterior))
        inicio = dia
        anterior = dia
    }
    trocos.add(Troco(inicio, anterior))

    return trocos
}

/**
 * Dias escolhidos que ainda podem ser marcados: ficam de fora os que já estão cobertos por uma
 * ausência (férias, baixa, folga, feriado — a tabela não distingue).
 *
 * Marcar por cima seria sobrepor dois registos no mesmo dia, e o calendário só mostra o
 * primeiro: o utilizador ficaria com uma ausência invisível na base de dados. Devolve os dias
 * por ordem, que é como o resto do painel os trata.
 */
fun diasSemAusencia(epochDays: Collection<Long>, ausencias: List<Ausencia>): List<Long> {
    if (epochDays.isEmpty()) return emptyList()
    return epochDays.toSortedSet().filter { dia ->
        ausencias.none { ausencia -> dia >= ausencia.dataInicio && dia <= ausencia.dataFim }
    }
}

/** "1 dia selecionado" / "N dias selecionados" — o título do painel. */
fun tituloDaSelecao(numDias: Int): String =
    if (numDias == 1) "1 dia selecionado" else "$numDias dias selecionados"

/**
 * "1 já tem ausência e fica de fora" / "N já têm ausência e ficam de fora".
 *
 * Só se mostra quando há dias deixados de fora; com zero não se escreve nada.
 */
fun textoDiasComAusencia(numDias: Int): String =
    if (numDias == 1) "1 já tem ausência e fica de fora"
    else "$numDias já têm ausência e ficam de fora"

/**
 * "2 ao fim de semana: as férias não os gastam" — a nota secundária do painel de seleção quando
 * a seleção apanha dias de trabalho que caem a sábado ou domingo.
 *
 * É o que explica a diferença entre o número do painel ("3 com turno na escala") e o que as
 * férias vão realmente gastar: uma ausência de férias num fim de semana passa o dia a folga
 * efetiva e não consome dias ([diasConsumidos] também não os conta). Só se escreve quando há
 * pelo menos um — com zero não há nada a explicar e a linha não aparece.
 */
fun textoFimDeSemanaDaSelecao(diasNoFimDeSemana: Int): String? = when {
    diasNoFimDeSemana <= 0 -> null
    diasNoFimDeSemana == 1 -> "1 ao fim de semana: as férias não o gastam"
    else -> "$diasNoFimDeSemana ao fim de semana: as férias não os gastam"
}

/**
 * As datas escolhidas por extenso, em português, do mais curto que se leia bem:
 *
 * - 1 dia → "15 de dezembro";
 * - 2 dias seguidos → "15 e 16 de dezembro";
 * - 3 ou mais dias seguidos → "15 a 22 de dezembro";
 * - dias soltos no mesmo mês → "3, 7 e 20 de dezembro";
 * - a atravessar meses → "29 de novembro a 1 de dezembro";
 * - a atravessar anos → cada data leva o ano e o mês abreviado ("30 dez 2026 a 2 jan 2027"),
 *   porque "30 de dezembro a 2 de janeiro" não diz de que ano é cada ponta e, por extenso com os
 *   dois anos, o texto passava a três linhas no painel.
 */
fun textoDasDatas(epochDays: Collection<Long>): String {
    if (epochDays.isEmpty()) return ""

    val dias = epochDays.toSortedSet().toList()
    val datas = dias.map { LocalDate.ofEpochDay(it) }
    val primeiro = datas.first()
    val ultimo = datas.last()
    // O ano só se escreve quando a seleção atravessa dois anos: "30 de dezembro e 2 de janeiro"
    // não diz de que ano é cada ponta, mas "15 e 16 de dezembro" já se lê bem sem ele.
    val incluirAno = primeiro.year != ultimo.year
    val mesmoMes = !incluirAno && primeiro.month == ultimo.month
    val trocos = trocosSeguidos(dias)

    if (trocos.size == 1) {
        val inicio = LocalDate.ofEpochDay(trocos.first().dataInicio)
        val fim = LocalDate.ofEpochDay(trocos.first().dataFim)

        return when {
            dias.size == 1 -> dataPorExtenso(inicio, incluirAno)
            dias.size == 2 && mesmoMes ->
                "${inicio.dayOfMonth} e ${fim.dayOfMonth} de ${nomeDoMes(inicio.month)}"
            dias.size == 2 ->
                "${dataPorExtenso(inicio, incluirAno)} e ${dataPorExtenso(fim, incluirAno)}"
            mesmoMes -> "${inicio.dayOfMonth} a ${fim.dayOfMonth} de ${nomeDoMes(inicio.month)}"
            else -> "${dataPorExtenso(inicio, incluirAno)} a ${dataPorExtenso(fim, incluirAno)}"
        }
    }

    // Vários troços: com todos os dias no mesmo mês chega o número do dia; a atravessar meses
    // cada data leva o seu mês. A vírgula separa e o "e" fecha a lista, como numa frase.
    val partes = if (mesmoMes) {
        datas.map { "${it.dayOfMonth}" }
    } else {
        datas.map { dataPorExtenso(it, incluirAno) }
    }
    val lista = if (partes.size == 1) {
        partes.first()
    } else {
        partes.dropLast(1).joinToString(", ") + " e " + partes.last()
    }

    return if (mesmoMes) "$lista de ${nomeDoMes(primeiro.month)}" else lista
}

/**
 * "30 dez 2026" — a forma curta de uma data quando o intervalo atravessa dois anos.
 *
 * O mês vai abreviado e sem o ponto final (a convenção do resto da app, ver o simulador de IRS):
 * os dois anos por extenso faziam o texto ocupar três linhas no painel do calendário.
 */
private fun dataCurta(data: LocalDate): String =
    "${data.dayOfMonth} ${nomeDoMesAbreviado(data.month)} ${data.year}"

/**
 * "15 de dezembro" por extenso; "30 dez 2026" (curta, com o ano) quando o intervalo atravessa
 * dois anos.
 */
private fun dataPorExtenso(data: LocalDate, incluirAno: Boolean): String =
    if (incluirAno) {
        dataCurta(data)
    } else {
        "${data.dayOfMonth} de ${nomeDoMes(data.month)}"
    }

private fun nomeDoMes(mes: Month): String =
    mes.getDisplayName(TextStyle.FULL, Locale("pt", "PT")).lowercase(Locale("pt", "PT"))

/** "dez" — abreviado e sem o ponto final que o locale português acrescenta. */
private fun nomeDoMesAbreviado(mes: Month): String =
    mes.getDisplayName(TextStyle.SHORT, Locale("pt", "PT"))
        .removeSuffix(".")
        .lowercase(Locale("pt", "PT"))
