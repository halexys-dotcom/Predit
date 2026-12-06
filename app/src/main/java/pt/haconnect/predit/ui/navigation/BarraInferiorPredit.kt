package pt.haconnect.predit.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.haconnect.predit.R

/**
 * Altura mínima do conteúdo da barra, sem o inset do sistema.
 *
 * O `NavigationBar` do Material fica sempre nos 80 dp: a altura é fixa no componente (um
 * `defaultMinSize(minHeight = 80.dp)` tanto na barra como em cada item), e por isso não há modifier
 * que a reduza sem cortar a pílula ou o rótulo. A barra é desenhada aqui com as mesmas peças — a
 * mesma `Surface`, a mesma `Row`, a mesma pílula de seleção, o mesmo ícone de 24 dp e o mesmo
 * rótulo — mas com esta altura mínima.
 *
 * É um mínimo, não uma altura fixa: com a letra do sistema maior o rótulo cresce e a barra cresce
 * com ele (nunca corta). A zona de gestos por baixo continua a ser o inset do sistema, aplicado por
 * fora destes 64 dp.
 */
private val ALTURA_MINIMA_DA_BARRA = 64.dp

/** Altura mínima de cada separador: o toque nunca fica abaixo dos 48 dp recomendados. */
private val ALTURA_MINIMA_DO_SEPARADOR = 64.dp

/** Pílula do separador selecionado, com as medidas do Material (64 × 32 dp). */
private val LARGURA_DA_PILULA = 64.dp

/** Altura da pílula; o ícone de 24 dp fica centrado lá dentro. */
private val ALTURA_DA_PILULA = 32.dp

/** Folga entre a pílula e o rótulo — a mesma do Material. */
private val FOLGA_PILULA_ROTULO = 4.dp

/** Folga entre separadores — a mesma do Material. */
private val FOLGA_ENTRE_SEPARADORES = 8.dp

/**
 * Barra inferior da app: Escala · Horas · Turnos · Mais.
 *
 * Substitui o `NavigationBar` do Material para a barra ficar 16 dp mais baixa mantendo tudo o que
 * ele dava: a cor do container, a pílula do separador ativo, o ícone e o rótulo sempre visíveis. A
 * semântica é a mesma de um separador de tabuleiro — `selectable` com papel de tab —, para o
 * separador ativo continuar marcado como selecionado (leitor de ecrã e uiautomator) e os quatro
 * continuarem a ser quatro itens tocáveis.
 *
 * @param destinoSelecionado separador ativo, ou `null` quando nenhuma rota da barra está aberta
 * @param onSelecionar chamado com o separador tocado
 */
@Composable
internal fun BarraInferiorPredit(
    destinoSelecionado: Destino?,
    onSelecionar: (Destino) -> Unit
) {
    Surface(
        color = NavigationBarDefaults.containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        // O Material usa elevação zero aqui; a barra é a mesma cor, sem véu por cima.
        tonalElevation = NavigationBarDefaults.Elevation
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Por fora da altura mínima: a faixa dos gestos do sistema soma-se aos 64 dp, tal
                // como no NavigationBar.
                .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                .heightIn(min = ALTURA_MINIMA_DA_BARRA)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(FOLGA_ENTRE_SEPARADORES),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Destino.entries.forEach { destino ->
                SeparadorDaBarra(
                    destino = destino,
                    selecionado = destino == destinoSelecionado,
                    onClick = { onSelecionar(destino) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SeparadorDaBarra(
    destino: Destino,
    selecionado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = ALTURA_MINIMA_DO_SEPARADOR)
            .selectable(
                selected = selecionado,
                onClick = onClick,
                // Sem ripple no separador inteiro, como no Material: o toque é indicado pela
                // pílula e pela mudança de cor.
                interactionSource = null,
                indication = null,
                role = Role.Tab
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(width = LARGURA_DA_PILULA, height = ALTURA_DA_PILULA)
                    .clip(CircleShape)
                    .background(
                        if (selecionado) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            Color.Transparent
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                IconeDoDestino(
                    destino = destino,
                    tint = if (selecionado) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Spacer(Modifier.height(FOLGA_PILULA_ROTULO))
            Text(
                text = destino.titulo,
                // Uma linha, mas sem reticências: se a letra do sistema for grande o rótulo
                // empurra a barra para baixo em vez de aparecer cortado.
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                style = MaterialTheme.typography.labelSmall,
                color = if (selecionado) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = FOLGA_PILULA_ROTULO)
            )
        }
    }
}

/**
 * Ícone de cada separador da barra inferior, com o título como descrição de acessibilidade.
 *
 * Os separadores Escala, Turnos e Mais mantêm os `ImageVector` do Material de sempre. O das Horas
 * passa a ser o relógio de traço da maqueta, num vector drawable (`ic_barra_horas`: 24×24, traço de
 * 2, pontas e cantos redondos, sem preenchimento) — o `Icon` pinta-o com a cor do tema, tal e qual
 * como pinta os outros, por isso o traço tem o mesmo peso e a mesma cor selecionada/não selecionada.
 */
@Composable
private fun IconeDoDestino(destino: Destino, tint: Color) {
    when (destino) {
        Destino.CALENDARIO -> Icon(
            Icons.Default.DateRange,
            contentDescription = destino.titulo,
            tint = tint
        )
        Destino.HORARIO -> Icon(
            painter = painterResource(R.drawable.ic_barra_horas),
            contentDescription = destino.titulo,
            tint = tint
        )
        Destino.TURNOS -> Icon(
            Icons.Default.Refresh,
            contentDescription = destino.titulo,
            tint = tint
        )
        Destino.MAIS -> Icon(
            Icons.Default.MoreVert,
            contentDescription = destino.titulo,
            tint = tint
        )
    }
}
