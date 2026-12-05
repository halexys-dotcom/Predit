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
 *    ver [duracaoMinutos]), a hora de início do **turno efetivo** — a mesma que o primeiro cartão
 *    do "Detalhe do Dia" escreve em "Horário: 13:00 - 21:00";
 * 3. nem um nem outro — nada (null).
 *
 * É a mesma hora que o "Detalhe do Dia" mostra: o cartão do **"Registo real"** quando há registo
 * (lê `diaReal.inicioMin`, o campo 1 da lista acima) e o cartão do **"Horário"** quando não há
 * (lê `tipoTurnoEfetivo.inicioMin`, o campo 2). A célula nunca diz uma hora que o detalhe não diga.
 *
 * Só os dias de categoria TRABALHO têm hora de entrada:
 * - folga, férias, baixa e feriado não têm horário nenhum a mostrar (o `inicioMin` deles é 0 no
 *   catálogo, e um "00:00" por baixo do chip lia-se como um turno da meia-noite), e um dia sem
 *   turno efetivo também não tem o que mostrar;
 * - uma **ausência efetiva** ([ausenciaEfetiva]) corta a linha mesmo que o turno efetivo seja de
 *   trabalho e o registo real tenha horas: nesse dia o detalhe também escreve "Sem horário";
 * - um registo real de categoria que não é de trabalho ([categoriaDoRegistoReal], o tipo guardado
 *   em `DiaReal.tipoTurnoId`) também não dá hora — o dia não foi trabalho, mesmo que tenha horas
 *   gravadas.
 *
 * Sem segundos: "HH:mm", a régua do resto da app ([formatarHoraMin]).
 */
fun horaDeEntradaNaCelula(
    tipoEfetivo: TipoTurno?,
    diaReal: DiaReal? = null,
    ausenciaEfetiva: Ausencia? = null,
    categoriaDoRegistoReal: CategoriaTurno? = null
): String? {
    if (ausenciaEfetiva != null) return null
    if (tipoEfetivo == null || tipoEfetivo.categoria != CategoriaTurno.TRABALHO) return null

    if (diaReal != null) {
        if (categoriaDoRegistoReal != null && categoriaDoRegistoReal != CategoriaTurno.TRABALHO) {
            return null
        }
        if (temHoras(diaReal)) return formatarHoraMin(diaReal.inicioMin)
    }

    return formatarHoraMin(tipoEfetivo.inicioMin)
}

/**
 * O registo real deste dia tem jornada? A app já responde a isto em três sítios ([duracaoMinutos]
 * > 0: a importação, a agenda e o estimador), e um registo de 0/0 é um dia sem horas — não um dia
 * a começar à meia-noite. A meia-noite a sério tem fim, e fim dá duração.
 */
private fun temHoras(diaReal: DiaReal): Boolean =
    duracaoMinutos(diaReal.inicioMin, diaReal.fimMin, diaReal.pausaMin) > 0
