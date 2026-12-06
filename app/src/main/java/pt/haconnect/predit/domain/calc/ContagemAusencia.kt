package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.CategoriaTurno
import java.time.DayOfWeek
import java.time.LocalDate

fun diasConsumidos(
    inicio: Long,
    fim: Long,
    feriados: Set<Long>
): Int {
    var count = 0
    var curr = LocalDate.ofEpochDay(inicio)
    val fimDate = LocalDate.ofEpochDay(fim)
    while (!curr.isAfter(fimDate)) {
        val dow = curr.dayOfWeek
        val ehDiaUtil = dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY
        if (ehDiaUtil && curr.toEpochDay() !in feriados) {
            count++
        }
        curr = curr.plusDays(1)
    }
    return count
}

/**
 * Quantos destes dias têm um turno de trabalho na escala.
 *
 * É a contagem que o editor de ausências mostra na pré-visualização ("N dias com turno na
 * escala") e a que o painel de seleção da Escala repete ao escolher dias. Vive aqui, e não
 * dentro dos ecrãs, para os dois dizerem o mesmo número e para se poder testar sem Compose.
 *
 * Regra: conta o dia se o turno **projetado** (rotação em vigor, ou o dia importado no modo
 * PDF) for de categoria TRABALHO e o dia não for feriado. Um feriado não gasta direito de
 * férias e não é substituído — já não era dia de trabalho na escala.
 *
 * [ignorarFimDeSemana] responde à regra das férias: em [aplicarAusencias] uma ausência de férias
 * num sábado ou domingo passa o dia a folga efetiva e o [diasConsumidos] não conta fins de
 * semana — as férias não os gastam. O editor passa `true` quando o tipo escolhido é de categoria
 * FERIAS, para o contador bater com o calendário que ele mostra por baixo; uma baixa não tem
 * essa regra e fica com a contagem toda. O valor por omissão é a contagem de sempre, e é o que o
 * painel de seleção usa — ali o tipo ainda não está escolhido.
 *
 * Não olha para ausências: quem chama passa os dias que lhe interessam (o editor passa o
 * intervalo todo; o painel passa só os que ainda podem ser marcados).
 */
fun diasComTurnoNaEscala(
    epochDays: Collection<Long>,
    aplicacoes: List<AplicacaoVigente>,
    categoriasPorTipo: Map<Long, CategoriaTurno>,
    feriados: Set<Long>,
    ignorarFimDeSemana: Boolean = false
): Int = epochDays.count { dia ->
    val categoria = projetarDia(dia, aplicacoes).tipoTurnoId?.let { categoriasPorTipo[it] }
    categoria == CategoriaTurno.TRABALHO &&
        dia !in feriados &&
        !(ignorarFimDeSemana && ehFimDeSemana(dia))
}

/** Sábado ou domingo — o que as férias não gastam. */
private fun ehFimDeSemana(epochDay: Long): Boolean {
    val dow = LocalDate.ofEpochDay(epochDay).dayOfWeek
    return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY
}
