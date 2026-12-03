package pt.haconnect.predit.domain.calc

const val MINUTOS_POR_DIA = 1440

/**
 * Duração efetiva de um turno, em minutos, já descontada a pausa.
 * Turnos que atravessam a meia-noite são tratados por aritmética modular.
 *
 * Nunca é negativa: uma pausa maior do que a presença (o editor deixa escrevê-la, e não é a pausa
 * que se desconta duas vezes) vale uma duração de zero, não um dia que "rende" menos do que nada.
 * Sem isto, um dia gravado a 00:00-00:00 com 30 min de pausa somava −30 ao total do mês.
 */
fun duracaoMinutos(inicioMin: Int, fimMin: Int, pausaMin: Int): Int {
    val bruta = presencaMinutos(inicioMin, fimMin)
    return (bruta - pausaMin).coerceAtLeast(0)
}

/**
 * Tempo de presença em minutos, sem descontar a pausa: (fim − início) mod 24 h.
 *
 * Um turno que atravessa a meia-noite dá a volta ao dia (16:00-07:00 = 900 min) e 00:00-00:00 vale
 * zero — não um dia inteiro.
 */
fun presencaMinutos(inicioMin: Int, fimMin: Int): Int =
    Math.floorMod(fimMin - inicioMin, MINUTOS_POR_DIA)

/**
 * Se a pausa é maior do que a presença do dia.
 *
 * É a validação do editor do dia real: uma pausa de 60 min num turno de 08:00 às 08:30 não é um dia
 * de trabalho, é um engano de escrita, e o dia não se grava. Igual à presença passa (o dia vale
 * zero horas, como nos dias de 00:00-00:00): só o que é *maior* é recusado.
 */
fun pausaMaiorDoQueOTrabalho(inicioMin: Int, fimMin: Int, pausaMin: Int): Boolean =
    pausaMin > presencaMinutos(inicioMin, fimMin)

fun formatarHoraMin(minutos: Int): String {
    val h = minutos / 60
    val m = minutos % 60
    return "%02d:%02d".format(h, m)
}
