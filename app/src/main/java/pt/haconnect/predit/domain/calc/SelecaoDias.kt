package pt.haconnect.predit.domain.calc

/**
 * Dias escolhidos na grelha da Escala para marcar ausências em lote (férias, baixa).
 *
 * O estado são só duas coisas: o conjunto de dias escolhidos ([dias], em epochDay) e a
 * [ancora] — o último dia tocado, de onde parte o intervalo do toque longo. A âncora pode
 * sobreviver a um dia que já foi retirado da seleção; é isso que permite tocar duas vezes no
 * mesmo dia (tirar) e depois estender a partir dele outra vez.
 *
 * Domínio puro: epochDay e nada mais. Quem desenha e quem grava são o EscalaScreen e o
 * EscalaViewModel; aqui só se decide o que fica selecionado.
 */
data class SelecaoDias(
    val dias: Set<Long> = emptySet(),
    val ancora: Long? = null
) {
    val vazia: Boolean get() = dias.isEmpty()
}

/** Entra no modo de seleção com um dia já escolhido (o toque longo fora do modo). */
fun entrarNaSelecao(dia: Long): SelecaoDias = SelecaoDias(dias = setOf(dia), ancora = dia)

/**
 * Junta ou tira [dia] da seleção e faz dele a âncora nova.
 *
 * É o toque normal dentro do modo de seleção: o dia que se toca passa sempre a ser o ponto de
 * partida do próximo intervalo, tenha sido somado ou retirado.
 */
fun alternarDia(selecao: SelecaoDias, dia: Long): SelecaoDias {
    val novos = if (dia in selecao.dias) selecao.dias - dia else selecao.dias + dia
    return SelecaoDias(dias = novos, ancora = dia)
}

/**
 * Soma o intervalo inteiro entre a âncora e [dia], inclusive, em qualquer sentido.
 *
 * O toque longo tanto vale para a frente como para trás da âncora. A âncora **não** anda: o
 * intervalo seguinte continua a partir do mesmo dia, que é o que deixa emendar troços seguidos
 * sem recomeçar a seleção.
 *
 * Sem âncora não há intervalo nenhum a desenhar: fica só o dia tocado, que passa a ser a âncora.
 * Na prática isto já não acontece no ecrã — desde a fase 5, ronda 4, a seleção vazia fecha o modo,
 * por isso a âncora existe sempre que há toque longo dentro dele; o caso fica coberto para a
 * função não depender de quem a chama.
 */
fun estenderSelecao(selecao: SelecaoDias, dia: Long): SelecaoDias {
    val ancora = selecao.ancora ?: return entrarNaSelecao(dia)
    val de = minOf(ancora, dia)
    val ate = maxOf(ancora, dia)
    return SelecaoDias(dias = selecao.dias + (de..ate), ancora = ancora)
}
