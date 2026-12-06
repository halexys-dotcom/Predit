package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * Categorias que se podem marcar como ausência, pela ordem em que o catálogo as apresentar.
 *
 * A FOLGA volta a estar aqui na 3.0. A 2.6 tinha-a tirado (só férias e baixa) e com isso perdeu-se
 * a **troca de folga**: dar a folga num dia que a escala dava como turno deixou de ter por onde se
 * marcar. Um registo manual de 00:00–00:00 não serve de substituto — o estimador conta-o como
 * atraso do dia (ver `minutosAtrasoDoDia`), enquanto um dia dentro de uma ausência não conta atraso
 * nenhum. O FERIADO continua de fora: é um dia da escala, não uma ausência a marcar.
 */
private val CATEGORIAS_DE_AUSENCIA = setOf(
    CategoriaTurno.FERIAS,
    CategoriaTurno.BAIXA,
    CategoriaTurno.FOLGA
)

/**
 * Tipos que o editor de ausências oferece: os **ativos** de categoria FÉRIAS, BAIXA ou FOLGA,
 * pela ordem do catálogo (não por categoria: quem ordena é o catálogo dos Turnos).
 *
 * O painel de seleção da Escala não usa esta lista — marca férias e baixa, cada uma com o primeiro
 * tipo ativo da sua categoria ([primeiroTipoAtivoDaCategoria]). A folga marca-se no editor, uma
 * ausência de cada vez, que é o que a troca de folga precisa.
 *
 * [tipoEmEdicao] é o tipo da ausência que se está a editar (null ao criar): entra sempre na
 * lista, mesmo que seja FERIADO ou um tipo já desativado. Sem isso, abrir uma ausência antiga para
 * mudar a nota trocava-lhe o tipo pelo primeiro da lista sem o utilizador pedir.
 */
fun tiposAusenciaOferecidos(
    tipos: List<TipoTurno>,
    tipoEmEdicao: TipoTurno? = null
): List<TipoTurno> {
    val oferecidos = tipos.filter { it.ativo && it.categoria in CATEGORIAS_DE_AUSENCIA }
    if (tipoEmEdicao == null) return oferecidos
    if (oferecidos.any { it.id == tipoEmEdicao.id }) return oferecidos
    return oferecidos + tipoEmEdicao
}

/**
 * Primeiro tipo ativo de uma categoria, pela ordem do catálogo — o que o painel de seleção usa
 * em "Marcar férias" e "Marcar baixa" quando há mais do que um tipo ativo.
 *
 * Devolve null quando não há nenhum: aí não se marca nada e o painel explica porquê.
 */
fun primeiroTipoAtivoDaCategoria(tipos: List<TipoTurno>, categoria: CategoriaTurno): TipoTurno? =
    tipos.firstOrNull { it.ativo && it.categoria == categoria }
