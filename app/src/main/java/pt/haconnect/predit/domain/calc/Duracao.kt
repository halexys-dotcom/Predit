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
    val bruta = Math.floorMod(fimMin - inicioMin, MINUTOS_POR_DIA)
    return (bruta - pausaMin).coerceAtLeast(0)
}

fun formatarHoraMin(minutos: Int): String {
    val h = minutos / 60
    val m = minutos % 60
    return "%02d:%02d".format(h, m)
}
