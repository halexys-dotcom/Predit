package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * Um dia do mês tal como o painel do rodapé da Escala o vê: o **tipo do chip** — o mesmo que o
 * calendário desenha ([tipoDoChip]) — e a ausência que o dia realmente tem ([aplicarAusencias]).
 */
data class DiaDaContagem(
    val tipoChip: TipoTurno?,
    val ausenciaEfetiva: Ausencia? = null
)

/** Os dois contadores do rodapé que dependem dos chips do mês. */
data class ContagemDoMes(val numTurnos: Int, val numFolgas: Int)

/**
 * Conta os turnos e as folgas de um mês pelo **tipo do chip** de cada dia, não pelo tipo efetivo da
 * escala.
 *
 * Porquê: numa troca de folga — folga marcada a 10 de dezembro e o dia 12, que a escala dava como
 * folga, registado como CC — o calendário mostra o chip CC no dia 12, e o painel contava-o como
 * Folga (Turnos 19 · Folgas 11 com 20 chips de turno e 10 de folga). O tipo efetivo é o que a
 * escala previa; o chip é o que o utilizador vê, e o painel tem de contar o mesmo que ele. Pelo
 * mesmo motivo a hora da célula passou a sair do chip ([horaDeEntradaNaCelula]).
 *
 * As regras de contagem, dia a dia, são as de sempre:
 * - um dia só conta como turno se o chip for de categoria TRABALHO **e** não houver ausência
 *   efetiva. Uma ausência de Folga sobre um turno põe um chip Folga no dia, por isso também não
 *   conta como turno;
 * - uma ausência de Folga conta em **Folgas e em Ausências**: o chip dela é Folga e o número de
 *   ausências continua a ser o das ausências efetivas do mês (não passa por aqui);
 * - férias e baixa não contam nem como turno nem como folga — o chip é Férias/Baixa;
 * - férias num fim de semana caem na folga que [aplicarAusencias] lhes dá e contam como folga,
 *   como sempre contaram;
 * - um feriado não conta para nenhum dos dois — o chip é Feriado.
 *
 * O total de horas não passa por aqui: é a soma de [minutosDoDiaNaEscala], e essa não mudou.
 */
fun contarTurnosEFolgas(diasDoMes: List<DiaDaContagem>): ContagemDoMes =
    ContagemDoMes(
        numTurnos = diasDoMes.count { dia ->
            dia.ausenciaEfetiva == null && dia.tipoChip?.categoria == CategoriaTurno.TRABALHO
        },
        numFolgas = diasDoMes.count { dia ->
            dia.tipoChip?.categoria == CategoriaTurno.FOLGA
        }
    )
