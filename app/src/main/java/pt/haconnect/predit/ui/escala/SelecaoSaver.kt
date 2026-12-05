package pt.haconnect.predit.ui.escala

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import pt.haconnect.predit.domain.calc.SelecaoDias

/**
 * Guarda o modo de seleção da Escala através de uma morte do processo (ou da rotação do ecrã).
 *
 * Não há `Saver` automático para um `Set<Long>` dentro de uma data class, e um conjunto de dias
 * escolhidos à mão não se pode perder porque o Android decidiu recriar a Activity: o
 * utilizador perde a seleção e não sabe porquê. A lista é plana — a âncora primeiro e os dias
 * por ordem a seguir — para ficar pequena na memória do estado.
 *
 * A âncora ausente vai como `-1`: epochDay é sempre positivo (1970 em diante), por isso o
 * sentinela não colide com nenhum dia.
 */
val SelecaoSaver: Saver<SelecaoDias, Any> = listSaver(
    save = { selecao -> listOf(selecao.ancora ?: -1L) + selecao.dias.sorted() },
    restore = { lista ->
        SelecaoDias(
            dias = lista.drop(1).toSet(),
            ancora = lista.firstOrNull()?.takeIf { it >= 0L }
        )
    }
)
