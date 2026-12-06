package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * A hora de entrada que a célula do calendário da Escala mostra por baixo do chip do turno —
 * "12:00" — ou null quando o dia não leva segunda linha.
 *
 * **A hora é a do registo real quando ele tem horas.** Até à ronda 7 a célula mostrava sempre a
 * hora de início do turno *tipo* e, num dia em que o registo real diz outra coisa, ficava a
 * mentir: o dia 5 de dezembro tem o tipo "Turno" das 13:00 às 21:00, mas o registo real é das
 * 12:00 às 20:00, e a célula dizia 13:00. Passa a haver uma ordem:
 *
 * 1. **registo real do dia** com horas ([DiaReal.inicioMin]) — "12:00";
 * 2. sem registo real, ou com um registo sem horas (0/0, o que a app trata como "não trabalhei":
 *    ver [duracaoMinutos]), a hora de início do **tipo do chip** — a mesma que o primeiro cartão
 *    do "Detalhe do Dia" escreve em "Horário: 13:00 - 21:00";
 * 3. nem um nem outro — nada (null).
 *
 * **Quem decide se o dia leva hora é a categoria do tipo do chip, não a do tipo efetivo da
 * escala** (fase 5, ronda 10). [tipoChip] é o tipo que o chip do calendário desenha — o mesmo que
 * [tipoDoChip] devolve — e é ele que manda:
 * - numa troca de folga, a escala previa Folga no dia 12 de dezembro e o registo real diz CC das
 *   13:00 às 21:00: o chip mostra o turno e a célula tem de mostrar a hora dele, a mesma do cartão
 *   "Registo real" do detalhe. Pela categoria do tipo efetivo (Folga) a célula ficava sem hora
 *   nenhuma, a negar o dia de trabalho que o chip mostra;
 * - no sentido inverso, um dia de turno cujo registo real é uma folga (0/0) mostra o chip Folga e
 *   não mostra hora;
 * - a hora de recurso (2.) é a do turno do chip: é o turno que o dia mostra, não o que a escala
 *   previa antes da troca.
 *
 * O resto da regra é o de sempre:
 * - só os dias de categoria TRABALHO têm hora de entrada: folga, férias, baixa e feriado não têm
 *   horário nenhum a mostrar (o `inicioMin` deles é 0 no catálogo, e um "00:00" por baixo do chip
 *   lia-se como um turno da meia-noite), e um dia sem tipo no chip também não tem o que mostrar;
 * - uma **ausência efetiva** ([ausenciaEfetiva]) corta a linha mesmo que o tipo do chip seja de
 *   trabalho e o registo real tenha horas: nesse dia o detalhe também escreve "Sem horário";
 * - um registo real de categoria que não é de trabalho ([categoriaDoRegistoReal], o tipo guardado
 *   em `DiaReal.tipoTurnoId`) também não dá hora — o dia não foi trabalho, mesmo que tenha horas
 *   gravadas.
 *
 * Sem segundos: "HH:mm", a régua do resto da app ([formatarHoraMin]).
 */
fun horaDeEntradaNaCelula(
    tipoChip: TipoTurno?,
    diaReal: DiaReal? = null,
    ausenciaEfetiva: Ausencia? = null,
    categoriaDoRegistoReal: CategoriaTurno? = null
): String? {
    if (ausenciaEfetiva != null) return null
    if (tipoChip == null || tipoChip.categoria != CategoriaTurno.TRABALHO) return null

    if (diaReal != null) {
        if (categoriaDoRegistoReal != null && categoriaDoRegistoReal != CategoriaTurno.TRABALHO) {
            return null
        }
        if (temHoras(diaReal)) return formatarHoraMin(diaReal.inicioMin)
    }

    return formatarHoraMin(tipoChip.inicioMin)
}

/**
 * O registo real deste dia tem jornada? A app já responde a isto em três sítios ([duracaoMinutos]
 * > 0: a importação, a agenda e o estimador), e um registo de 0/0 é um dia sem horas — não um dia
 * a começar à meia-noite. A meia-noite a sério tem fim, e fim dá duração.
 */
private fun temHoras(diaReal: DiaReal): Boolean =
    duracaoMinutos(diaReal.inicioMin, diaReal.fimMin, diaReal.pausaMin) > 0
