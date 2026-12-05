package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * Tipos que o editor de ausências oferece.
 *
 * A partir da 2.6 uma ausência é férias ou baixa: a folga e o feriado são dias da escala, não
 * ausências a marcar, e deixam de aparecer nas ausências **novas**. A tabela e o catálogo não
 * se tocam — a FOLGA continua a existir como tipo de turno, e uma ausência antiga de FOLGA
 * continua a ler-se no calendário como sempre.
 *
 * [tipoEmEdicao] é o tipo da ausência que se está a editar (null ao criar): entra sempre na
 * lista, mesmo que seja FOLGA, FERIADO ou um tipo já desativado. Sem isso, abrir uma ausência
 * antiga para mudar a nota trocava-lhe o tipo pelo primeiro da lista sem o utilizador pedir.
 */
fun tiposAusenciaOferecidos(
    tipos: List<TipoTurno>,
    tipoEmEdicao: TipoTurno? = null
): List<TipoTurno> {
    val oferecidos = tipos.filter {
        it.ativo && (it.categoria == CategoriaTurno.FERIAS || it.categoria == CategoriaTurno.BAIXA)
    }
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
