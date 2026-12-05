package pt.haconnect.predit.ui.turnos

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.data.repository.RotacaoRepository
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.duracaoMinutos
import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.model.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TurnosScreen(
    modifier: Modifier = Modifier,
    onNavegarParaEditorTipoTurno: (Long?) -> Unit = {},
    onNavegarParaEditorRotacao: (Long?) -> Unit = {},
    onNavegarParaAplicarRotacao: (Long) -> Unit = {}
) {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val turnosViewModel: TurnosViewModel = viewModel(
        factory = TurnosViewModel.Factory(TipoTurnoRepository(db.tipoTurnoDao()))
    )
    val rotacoesViewModel: RotacoesViewModel = viewModel(
        factory = RotacoesViewModel.Factory(RotacaoRepository(db.rotacaoDao()))
    )

    val tiposTurno by turnosViewModel.tiposTurno.collectAsState()
    val rotacoesDetalhadas by rotacoesViewModel.rotacoesDetalhadas.collectAsState()
    val aplicacaoVigente by rotacoesViewModel.aplicacaoVigente.collectAsState()

    val mapaTipos = remember(tiposTurno) { tiposTurno.associateBy { it.id } }

    // v2.6 (fase 4) — o separador "Rotações" depende do modo de escala do contrato.
    val contratoRepository = remember { ContratoRepository(db.contratoDao()) }
    val contrato by contratoRepository.observar().collectAsState(initial = null)

    var abaSelecionada by remember { mutableIntStateOf(0) }

    val mostrarRotacoes = mostrarSeparadorRotacoes(
        tipoEscala = contrato?.tipoEscala,
        temRotacoes = rotacoesDetalhadas.isNotEmpty()
    )

    // Com o separador escondido não se pode ficar no separador que já não existe: quem estava nas
    // rotações quando o modo mudou vê os turnos, e não um ecrã vazio.
    val aba = if (mostrarRotacoes) abaSelecionada else 0

    // 12c C.1/C.2 — long press num tipo de turno abre o dialogo remover / desativar.
    var tipoParaAcao by remember { mutableStateOf<TipoTurno?>(null) }
    var tipoParaErro by remember { mutableStateOf<TipoTurno?>(null) }
    var mensagemErro by remember { mutableStateOf<String?>(null) }

    // 12d E - long press numa rotacao abre o dialogo de apagar.
    var rotacaoParaAcao by remember { mutableStateOf<Rotacao?>(null) }
    var mensagemErroRotacao by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier,
        // 12e A.2 - sem TopAppBar "Turnos e Rotações": ficam só os sub-separadores no topo.
        topBar = {
            Column(
                modifier = Modifier.statusBarsPadding()
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                TabRow(selectedTabIndex = aba) {
                    Tab(
                        selected = aba == 0,
                        onClick = { abaSelecionada = 0 },
                        text = { Text("Turnos") }
                    )
                    if (mostrarRotacoes) {
                        Tab(
                            selected = aba == 1,
                            onClick = { abaSelecionada = 1 },
                            text = { Text("Rotações") }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (aba == 0) {
                        onNavegarParaEditorTipoTurno(null)
                    } else {
                        onNavegarParaEditorRotacao(null)
                    }
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = if (aba == 0) "Adicionar tipo de turno" else "Adicionar rotação"
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (aba == 0) {
                if (tiposTurno.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Sem tipos de turno registados")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(tiposTurno, key = { it.id }) { tipo ->
                            CartaoTipoTurno(
                                tipo = tipo,
                                onClick = { onNavegarParaEditorTipoTurno(tipo.id) },
                                onLongClick = { tipoParaAcao = tipo }
                            )
                        }
                    }
                }
            } else {
                if (rotacoesDetalhadas.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Sem rotações registadas. Toque em + para criar.")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(rotacoesDetalhadas, key = { it.rotacao.id }) { detalhe ->
                            val ehVigente = aplicacaoVigente?.rotacaoId == detalhe.rotacao.id
                            CartaoRotacao(
                                rotacaoDetalhada = detalhe,
                                mapaTipos = mapaTipos,
                                ehVigente = ehVigente,
                                onLongClick = { rotacaoParaAcao = detalhe.rotacao },
                                onClickEditar = {
                                    onNavegarParaEditorRotacao(detalhe.rotacao.id)
                                },
                                onClickAplicar = {
                                    onNavegarParaAplicarRotacao(detalhe.rotacao.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // 12c C.2 — dialogo do long press: desativar (reversivel) ou apagar (definitivo).
    tipoParaAcao?.let { tipo ->
        AlertDialog(
            onDismissRequest = { tipoParaAcao = null },
            title = { Text("Remover \"${tipo.nome}\"?") },
            text = {
                Text(
                    "Podes desativar (deixa de aparecer na escala) ou apagar definitivamente. " +
                        "Só é possível apagar se nunca tiver sido usado em rotações, ausências ou registos."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        turnosViewModel.apagar(tipo.id) { sucesso, mensagem ->
                            tipoParaAcao = null
                            if (!sucesso) {
                                tipoParaErro = tipo
                                mensagemErro = mensagem
                            }
                        }
                    }
                ) {
                    Text("Apagar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            turnosViewModel.desativarOuAtivar(tipo.id, false)
                            tipoParaAcao = null
                        }
                    ) {
                        Text("Desativar")
                    }
                    TextButton(onClick = { tipoParaAcao = null }) {
                        Text("Cancelar")
                    }
                }
            }
        )
    }

    // 12c C.2 — o DELETE foi recusado (tipo em uso): oferece desativar em alternativa.
    mensagemErro?.let { msg ->
        AlertDialog(
            onDismissRequest = { mensagemErro = null },
            title = { Text("Não foi possível apagar") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(
                    onClick = {
                        tipoParaErro?.let { turnosViewModel.desativarOuAtivar(it.id, false) }
                        tipoParaErro = null
                        mensagemErro = null
                    }
                ) {
                    Text("Desativar em vez disso")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        tipoParaErro = null
                        mensagemErro = null
                    }
                ) {
                    Text("Fechar")
                }
            }
        )
    }

    // 12d E — long press numa rotação: apagar (só é possível se nunca tiver sido aplicada).
    rotacaoParaAcao?.let { rotacao ->
        AlertDialog(
            onDismissRequest = { rotacaoParaAcao = null },
            title = { Text("Apagar \"${rotacao.nome}\"?") },
            text = {
                Text(
                    "Só é possível apagar rotações que nunca tenham sido aplicadas à escala. " +
                        "Se já estiver em vigor, a app recusa apagar."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        rotacoesViewModel.apagarRotacao(rotacao.id) { sucesso, mensagem ->
                            rotacaoParaAcao = null
                            if (!sucesso) {
                                mensagemErroRotacao = mensagem
                            }
                        }
                    }
                ) {
                    Text("Apagar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { rotacaoParaAcao = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // 12d E — a rotação já foi usada: sem coluna "ativo" no schema, só resta informar.
    mensagemErroRotacao?.let { msg ->
        AlertDialog(
            onDismissRequest = { mensagemErroRotacao = null },
            title = { Text("Não foi possível apagar") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { mensagemErroRotacao = null }) {
                    Text("Fechar")
                }
            }
        )
    }

}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CartaoTipoTurno(
    tipo: TipoTurno,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val alpha = if (tipo.ativo) 1f else 0.5f

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .widthIn(min = 54.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(tipo.cor).copy(alpha = alpha))
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tipo.emoji ?: tipo.abreviatura.take(2),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        color = calcularCorTexto(tipo.cor)
                    )
                }

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tipo.nome,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
                        )
                        Text(
                            text = "(${tipo.abreviatura})",
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
                        )
                        if (!tipo.ativo) {
                            BadgeStatus(
                                texto = "Inativo",
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }

                    val textoHorario = if (tipo.categoria == CategoriaTurno.TRABALHO) {
                        val duracao = duracaoMinutos(tipo.inicioMin, tipo.fimMin, tipo.pausaMin)
                        "${formatarHoraMin(tipo.inicioMin)} - ${formatarHoraMin(tipo.fimMin)} (${formatarHoraMin(duracao)})"
                    } else {
                        "Sem horário"
                    }

                    Text(
                        text = textoHorario,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Editar tipo de turno",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CartaoRotacao(
    rotacaoDetalhada: RotacaoDetalhada,
    mapaTipos: Map<Long, TipoTurno>,
    ehVigente: Boolean,
    onLongClick: () -> Unit = {},
    onClickEditar: () -> Unit,
    onClickAplicar: () -> Unit
) {
    val rotacao = rotacaoDetalhada.rotacao
    val slots = rotacaoDetalhada.slots.sortedBy { it.posicao }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClickEditar,
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (slots.isNotEmpty()) {
                        MiniGrelhaPreview3x3(slots = slots, mapaTipos = mapaTipos)
                    }

                    TextoSemQuebra(
                        texto = rotacao.nome,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalButton(
                        onClick = onClickAplicar,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        TextoSemQuebra(
                            texto = "Aplicar",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Editar rotação",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (slots.isNotEmpty()) 46.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BadgeStatus(
                    texto = "${rotacaoDetalhada.comprimentoReal} Dias",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.Medium
                )

                if (ehVigente) {
                    BadgeStatus(
                        texto = "Em vigor",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniGrelhaPreview3x3(
    slots: List<RotacaoSlot>,
    mapaTipos: Map<Long, TipoTurno>,
    modifier: Modifier = Modifier
) {
    val maxSlots = minOf(slots.size, 9)
    val slotsPrevisualizados = slots.take(maxSlots)
    val numLinhas = (maxSlots + 2) / 3

    Column(
        modifier = modifier
            .width(36.dp)
            .height(36.dp)
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.extraSmall
            )
            .padding(3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        for (linha in 0 until numLinhas) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (col in 0 until 3) {
                    val index = linha * 3 + col
                    if (index < slotsPrevisualizados.size) {
                        val slot = slotsPrevisualizados[index]
                        val tipo = mapaTipos[slot.tipoTurnoId]
                        val cor = tipo?.let { Color(it.cor) } ?: MaterialTheme.colorScheme.surfaceVariant
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(cor)
                        )
                    } else {
                        Spacer(modifier = Modifier.size(8.dp))
                    }
                }
            }
        }
    }
}
