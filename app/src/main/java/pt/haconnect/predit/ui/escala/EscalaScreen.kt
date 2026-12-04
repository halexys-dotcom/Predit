package pt.haconnect.predit.ui.escala

// ATENÇÃO: qualquer texto em espaço apertado deve ser TextoSemQuebra
// (maxLines = 1, softWrap = false). Já houve 6 bugs de quebra neste projeto:
// "Hoj/e", "TRABALH/O", "Calendári/o", "B/M", "Em/vigo/r", "08:/0/0".
// Exceção: notas e frases de texto livre podem quebrar entre palavras.

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.prefs.NotificacoesStore
import pt.haconnect.predit.data.repository.AusenciaRepository
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.data.repository.DiaRealRepository
import pt.haconnect.predit.data.repository.MunicipioRepository
import pt.haconnect.predit.data.repository.RotacaoRepository
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.TIPO_ESCALA_PDF_MENSAL
import pt.haconnect.predit.domain.calc.abreviarPosto
import pt.haconnect.predit.domain.calc.avisoDeBateria
import pt.haconnect.predit.domain.calc.deveMostrarPedido
import pt.haconnect.predit.domain.calc.duracaoMinutos
import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.ui.notificacoes.AgendadorAvisos
import pt.haconnect.predit.ui.notificacoes.NotificationHelper
import pt.haconnect.predit.ui.turnos.CelulaTipoTurno
import pt.haconnect.predit.ui.turnos.TextoSemQuebra
import pt.haconnect.predit.ui.turnos.nomeFormatado
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EscalaScreen(
    modifier: Modifier = Modifier,
    onNavegarParaTurnos: () -> Unit = {},
    onNavegarParaImportarEscala: () -> Unit = {},
    onNavegarParaMarcarAusencia: (Long) -> Unit = {},
    onNavegarParaRegistoReal: (Long) -> Unit = {}
) {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val viewModel: EscalaViewModel = viewModel(
        factory = EscalaViewModel.Factory(
            rotacaoRepository = RotacaoRepository(db.rotacaoDao()),
            tipoTurnoRepository = TipoTurnoRepository(db.tipoTurnoDao()),
            ausenciaRepository = AusenciaRepository(db.ausenciaDao()),
            diaRealRepository = DiaRealRepository(db.diaRealDao()),
            planejamentoMesRepository = context.planejamentoMesRepository,
            municipioRepository = MunicipioRepository(db.municipioDao()),
            contratoRepository = ContratoRepository(db.contratoDao())
        )
    )

    val uiState by viewModel.uiState.collectAsState()

    val diasDaSemana = remember { listOf("S", "T", "Q", "Q", "S", "S", "D") }
    var diaSelecionadoParaDetalhe by remember { mutableStateOf<DiaMesEscala?>(null) }
    var ausenciaParaRemoverId by remember { mutableStateOf<Long?>(null) }

    // Pedido de autorização dos avisos de turno. Aparece uma só vez — no primeiro arranque e uma
    // vez a quem atualiza — e só aqui, depois da configuração inicial (o contrato bloqueia a app
    // antes de este ecrã existir). A partir daí quem liga e desliga os avisos são as Definições do
    // Android; a app não volta a perguntar, nem depois de um "Agora não".
    var pedidoDeAvisosVisivel by remember { mutableStateOf(false) }
    var pedidoDeAlarmesExatosVisivel by remember { mutableStateOf(false) }
    val escopoDoPedido = rememberCoroutineScope()

    // O pedido fica decidido, decida o utilizador o que decidir: marca-se que já se perguntou e
    // reagenda-se — se a permissão ficou dada os alarmes marcam-se, se não ficou o reagendar cancela
    // tudo. Sem "Alarmes e lembretes" (Android 12+) os avisos chegam atrasados, e é isso que o
    // segundo diálogo pede.
    val concluirPedidoDeAvisos: (Boolean) -> Unit = { permitido ->
        pedidoDeAvisosVisivel = false
        escopoDoPedido.launch {
            // NonCancellable: a promessa é não voltar a perguntar, mesmo que o utilizador saia
            // deste ecrã antes de a escrita terminar.
            withContext(NonCancellable) { NotificacoesStore(context).marcarPedidoInicialFeito() }
        }
        // O reagendamento corre no escopo do AgendadorAvisos, que não morre com o ecrã.
        AgendadorAvisos.reagendarEmSegundoPlano(context)
        pedidoDeAlarmesExatosVisivel = permitido && !AgendadorAvisos.podeMarcarExatos(context)
    }

    val permissaoDeNotificacoes = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedida -> concluirPedidoDeAvisos(concedida) }

    val definicoesDeAlarmesExatos = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // Voltámos das Definições: se permitiu, os alarmes passam a ser exatos.
        AgendadorAvisos.reagendarEmSegundoPlano(context)
    }

    LaunchedEffect(Unit) {
        val store = NotificacoesStore(context)
        val pedidoFeito = store.pedidoInicialFeito()
        val jaPermitido = NotificationManagerCompat.from(context).areNotificationsEnabled()

        if (deveMostrarPedido(pedidoFeito, jaPermitido)) {
            pedidoDeAvisosVisivel = true
        } else if (!pedidoFeito) {
            // Já permitidas: não há nada a pedir, só a marcar e a registar que já se perguntou.
            withContext(NonCancellable) { store.marcarPedidoInicialFeito() }
            AgendadorAvisos.reagendar(context)
        }
    }

    // 12c A.1 - sem TopAppBar "Escala": o separador inferior ja identifica o ecra.
    Scaffold(
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (!uiState.temEscalaAplicada) {
                // B4 — Estado Vazio
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )

                            // Fase 19: em modo PDF a app não projeta escala nenhuma — a mensagem
                            // diz o que falta e o botão abre o Importar escala, um toque a menos
                            // do que passar pelo Menu Mais (2.6).
                            val modoPdf = uiState.tipoEscala == TIPO_ESCALA_PDF_MENSAL
                            Text(
                                text = if (modoPdf) {
                                    "Sem escala neste mês. Importa a tua escala para começar."
                                } else {
                                    "Ainda não há escala. Cria uma rotação em Turnos e aplica-a."
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Button(
                                onClick = if (modoPdf) onNavegarParaImportarEscala else onNavegarParaTurnos,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (modoPdf) Icons.Default.Add else Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (modoPdf) "Importar escala" else "Ir para Turnos")
                            }
                        }
                    }
                }
            } else {
                // B1 — Vista Mensal Sem Scroll
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Cabeçalho com navegação de mês e centragem ótica perfeita
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Reserva de espaço à esquerda (36dp, mesma largura do IconButton "Hoje" — 12c A.2)
                        Box(
                            modifier = Modifier.width(36.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            // Espaço reservado para centragem ótica
                        }

                        // Centro: [←] [Mês Ano] [→]
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconeNavegacaoMes(onClick = { viewModel.mesAnterior() }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Mês anterior"
                                )
                            }

                            TextoSemQuebra(
                                texto = uiState.anoMesAtual.nomeMesFormatado(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            IconeNavegacaoMes(onClick = { viewModel.mesSeguinte() }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Mês seguinte"
                                )
                            }
                        }

                        // Direita: Ícone "Hoje" (largura fixa 36dp — 12c A.2)
                        Box(
                            modifier = Modifier.width(36.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (uiState.anoMesAtual != YearMonth.now()) {
                                IconeNavegacaoMes(onClick = { viewModel.irParaHoje() }) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = "Ir para hoje",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Cabeçalho dos dias da semana (S T Q Q S S D)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        diasDaSemana.forEach { dia ->
                            TextoSemQuebra(
                                texto = dia,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(bottom = 4.dp))

                    // Grelha do mês em 7 colunas (com suporte a swipe horizontal)
                    var dragOffset by remember { mutableFloatStateOf(0f) }

                    val semanas = remember(uiState.diasGrelha) {
                        uiState.diasGrelha.chunked(7)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .pointerInput(uiState.anoMesAtual) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (dragOffset > 50f) {
                                            viewModel.mesAnterior()
                                        } else if (dragOffset < -50f) {
                                            viewModel.mesSeguinte()
                                        }
                                        dragOffset = 0f
                                    },
                                    onHorizontalDrag = { _, dragAmount ->
                                        dragOffset += dragAmount
                                    }
                                )
                            },
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        semanas.forEach { semana ->
                            key(semana.firstOrNull()?.data?.toEpochDay() ?: 0L) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    semana.forEach { dia ->
                                        key(dia.data.toEpochDay()) {
                                            CelulaDiaCalendario(
                                                dia = dia,
                                                onClick = { diaSelecionadoParaDetalhe = dia },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Rodapé do Mês ( Totais: Turnos, Folgas, Ausências, Horas )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Turnos",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                Text(
                                    text = "${uiState.estatisticas.numTurnos}",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier
                                    .height(24.dp)
                                    .width(1.dp)
                            )

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Folgas",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                Text(
                                    text = "${uiState.estatisticas.numFolgas}",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier
                                    .height(24.dp)
                                    .width(1.dp)
                            )

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Ausências",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                Text(
                                    text = "${uiState.estatisticas.numAusencias}",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier
                                    .height(24.dp)
                                    .width(1.dp)
                            )

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Total Horas",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                val horas = uiState.estatisticas.totalMinutosTrabalho / 60
                                val minutos = uiState.estatisticas.totalMinutosTrabalho % 60
                                val textoHoras = if (minutos > 0) "${horas}h ${minutos}m" else "${horas}h"
                                Text(
                                    text = textoHoras,
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (uiState.estatisticas.fonte == FonteEstatistica.PLANEJAMENTO) {
                            Text(
                                text = "Fonte: planeamento importado",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(top = 2.dp, start = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // B3 — Detalhe do Dia (ModalBottomSheet)
        diaSelecionadoParaDetalhe?.let { dia ->
            val sheetState = rememberModalBottomSheetState()
            ModalBottomSheet(
                onDismissRequest = { diaSelecionadoParaDetalhe = null },
                sheetState = sheetState
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val dataExtenso = remember(dia.data) {
                        val df = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale("pt", "PT"))
                        val dataStr = dia.data.format(df)
                        val diaSemana = dia.data.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("pt", "PT"))
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "PT")) else it.toString() }
                        "$dataStr — $diaSemana"
                    }

                    Text(
                        text = dataExtenso,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    HorizontalDivider()

                    val tipo = dia.tipoTurnoEfetivo
                    if (tipo != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CelulaTipoTurno(tipo = tipo, tamanho = 40.dp, modifier = Modifier.size(40.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = tipo.nome,
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Categoria: ${tipo.categoria.nomeFormatado()}",
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (dia.ausencia != null && dia.tipoTurnoProjetado != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Turno projetado substituído: ${dia.tipoTurnoProjetado.nome} (${dia.tipoTurnoProjetado.abreviatura})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (tipo.categoria == CategoriaTurno.TRABALHO) {
                                    val duracao = duracaoMinutos(tipo.inicioMin, tipo.fimMin, tipo.pausaMin)
                                    Text(
                                        text = "Horário: ${formatarHoraMin(tipo.inicioMin)} - ${formatarHoraMin(tipo.fimMin)}",
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Duração: ${formatarHoraMin(duracao)}",
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Text(
                                        text = "Sem horário",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier.padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Sem escala definida",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }

                    if (dia.diaReal != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Registo real",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CelulaTipoTurno(
                                        tipo = dia.tipoTurnoChip,
                                        tamanho = 28.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = dia.tipoTurnoChip?.nome ?: "Sem tipo",
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (dia.ausencia != null) {
                                    // Há ausência marcada: o horário/duração originais
                                    // foram substituídos. Mostrar "Sem horário" tal como
                                    // no bloco "Turno projetado substituído" acima.
                                    Text(
                                        text = "Sem horário",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                } else {
                                    val dur = duracaoMinutos(dia.diaReal.inicioMin, dia.diaReal.fimMin, dia.diaReal.pausaMin)
                                    Text(
                                        text = "Horário: ${formatarHoraMin(dia.diaReal.inicioMin)} - ${formatarHoraMin(dia.diaReal.fimMin)}",
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Duração: ${formatarHoraMin(dur)}",
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                // Se há ausência marcada, não mostrar o posto — a ausência
                                // substituiu o turno, o posto original deixa de se aplicar.
                                if (dia.ausencia == null && !dia.diaReal.posto.isNullOrBlank()) {
                                    Text(
                                        text = "Posto: ${dia.diaReal.posto}",
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (!dia.diaReal.nota.isNullOrEmpty()) {
                                    Text(
                                        text = "Nota: ${dia.diaReal.nota}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // Ação de Registo Real
                    OutlinedButton(
                        onClick = {
                            val d = dia.data.toEpochDay()
                            diaSelecionadoParaDetalhe = null
                            onNavegarParaRegistoReal(d)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (dia.diaReal != null) "Editar registo" else "Registar horas")
                    }

                    // Ação de Ausência
                    val ausBruta = dia.ausenciaBruta
                    if (ausBruta == null) {
                        OutlinedButton(
                            onClick = {
                                val d = dia.data.toEpochDay()
                                diaSelecionadoParaDetalhe = null
                                onNavegarParaMarcarAusencia(d)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Marcar ausência")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                ausenciaParaRemoverId = ausBruta.id
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Remover ausência")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        ausenciaParaRemoverId?.let { id ->
            AlertDialog(
                onDismissRequest = { ausenciaParaRemoverId = null },
                title = { Text("Remover ausência?") },
                text = { Text("Tem a certeza que deseja remover esta ausência?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            ausenciaParaRemoverId = null
                            viewModel.removerAusencia(id) {
                                diaSelecionadoParaDetalhe = null
                                // Os dias da ausência voltam a ter turno: os avisos também.
                                AgendadorAvisos.reagendarEmSegundoPlano(context)
                            }
                        }
                    ) {
                        Text("Remover", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { ausenciaParaRemoverId = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        // Pedido de autorização dos avisos de turno. É o único sítio onde a app pede notificações:
        // o Mais deixou de ter interruptor próprio, e quem liga e desliga depois disto são as
        // Definições do Android.
        if (pedidoDeAvisosVisivel) {
            AlertDialog(
                // Só os botões fecham: um toque fora punha "Agora não" sem o utilizador saber, e
                // este pedido aparece uma só vez.
                onDismissRequest = {},
                title = { Text("Avisos de turno") },
                text = {
                    // Honor e Huawei congelam a app com o ecrã bloqueado e o aviso fica na fila: a
                    // esses, o diálogo diz logo o menu onde se autoriza a app a correr em segundo
                    // plano. Nas outras marcas não aparece nada.
                    val ajusteDeBateria = avisoDeBateria(Build.MANUFACTURER)

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "O Predit pode avisar-te na véspera, às 20:00, e 1 hora antes de cada " +
                                "turno, com o posto e o horário. Podes mudar isto quando quiseres nas " +
                                "definições do telemóvel."
                        )

                        ajusteDeBateria?.let { paragrafo ->
                            Text(paragrafo)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            // Android 13+: a permissão de notificações pede-se ao sistema. Abaixo
                            // do 13 já estão permitidas (ou o interruptor está nas Definições), e
                            // o pedido fica dado por respondido.
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !NotificationHelper.podeNotificar(context)
                            ) {
                                permissaoDeNotificacoes.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                concluirPedidoDeAvisos(
                                    NotificationManagerCompat.from(context).areNotificationsEnabled()
                                )
                            }
                        }
                    ) {
                        Text("Permitir")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { concluirPedidoDeAvisos(false) }) {
                        Text("Agora não")
                    }
                }
            )
        }

        // A permissão de notificações ficou dada, mas os alarmes exatos não. Só no Android 12+ há
        // esta permissão, e só se dá nas Definições — daí "Abrir definições".
        if (pedidoDeAlarmesExatosVisivel) {
            AlertDialog(
                onDismissRequest = { pedidoDeAlarmesExatosVisivel = false },
                title = { Text("Alarmes e lembretes") },
                text = {
                    Text(
                        "Para os avisos chegarem à hora certa, permite «Alarmes e lembretes» " +
                            "para o Predit."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pedidoDeAlarmesExatosVisivel = false
                            AgendadorAvisos.intentDeAlarmesExatos(context)
                                ?.let { definicoesDeAlarmesExatos.launch(it) }
                        }
                    ) {
                        Text("Abrir definições")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pedidoDeAlarmesExatosVisivel = false }) {
                        Text("Agora não")
                    }
                }
            )
        }
    }
}

/**
 * Fase 12c B.1 — chip largo da célula do calendário (estilo Supershift): ocupa a largura da célula
 * em vez de ser um círculo. O chip nunca é azul: a cor é sempre a do tipo de turno. O "hoje" marca-se
 * no fundo da célula e na data a negrito — nunca no chip, que ficava branco e escondia a cor do tipo
 * (uma folga ou umas férias de hoje liam-se como um dia sem tipo).
 */
@Composable
private fun ChipDiaCalendario(
    texto: String,
    corFundo: Color,
    corTexto: Color,
    modifier: Modifier = Modifier
) {
    val tamanhoFonte = when {
        texto.length <= 3 -> 10.sp
        texto.length <= 5 -> 9.sp
        else -> 7.5.sp
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(corFundo),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = texto,
            fontSize = tamanhoFonte,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            color = corTexto,
            textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                letterSpacing = (-0.3).sp
            )
        )
    }
}

/**
 * 12c A.2 — IconButton compacto (36dp) para a barra de navegação do mês.
 * O Modifier.size(36.dp) sozinho não chega: o Material3 impõe 48dp de área mínima de toque
 * (minimumInteractiveComponentSize). Aqui o mínimo é baixado para 36dp, de modo a que a barra
 * do mês meça 36dp em vez de 48dp.
 */
@Composable
private fun IconeNavegacaoMes(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(36.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun CelulaDiaCalendario(
    dia: DiaMesEscala,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alpha = if (dia.pertenceAoMesAtual) 1f else 0.38f
    val tipoChip = dia.tipoTurnoChip
    val ehModoEscuro = isSystemInDarkTheme()

    Surface(
        // 12c B.2 — precedência: feriado (azul no fundo da célula) > hoje > surface.
        // 13c C — o realce do "hoje" tem de se ver nos dois temas: branco translúcido no escuro
        // (como estava) e cinza no claro, onde o branco quase não se distinguia do fundo.
        color = when {
            dia.ehFeriado -> Color(0xFF2196F3).copy(alpha = 0.20f)
            dia.ehHoje -> if (ehModoEscuro) {
                Color.White.copy(alpha = 0.15f)
            } else {
                Color.Gray.copy(alpha = 0.35f)
            }
            else -> MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(4.dp),
        modifier = modifier
            .alpha(alpha)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 13a A - data e chip no topo da celula: com Arrangement.Top o espaco que sobra
            // fica vazio por baixo. Antes era SpaceBetween, que empurrava o chip para o fundo.
            Column(
                modifier = Modifier
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = "${dia.data.dayOfMonth}",
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    fontWeight = if (dia.ehHoje) FontWeight.Bold else FontWeight.Normal,
                    color = if (dia.ehHoje) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )

                if (tipoChip != null) {
                    // Se há ausência marcada, o posto do PDF é irrelevante — a ausência
                    // substitui o turno projetado e o chip deve mostrar o tipo da ausência.
                    val textoPosto = if (dia.ausencia == null) abreviarPosto(dia.diaReal?.posto) else null
                    val textoChip = textoPosto ?: tipoChip.abreviatura
                    // A cor do chip é a do tipo, tal e qual como está no catálogo (cores da app),
                    // também no dia de hoje: o realce do "hoje" fica no fundo da célula.
                    val corChip = if (tipoChip.ativo) Color(tipoChip.cor) else Color(0xFF546E7A)  // 12e D - tipos desativados em cinza
                    Spacer(modifier = Modifier.height(2.dp))
                    ChipDiaCalendario(
                        texto = textoChip,
                        corFundo = corChip,
                        corTexto = if (corChip.luminance() > 0.55f) Color.Black else Color.White,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Marcador de ausência (turno projetado por baixo)
            if (dia.ausencia != null && dia.tipoTurnoProjetado != null) {
                Box(
                    modifier = Modifier
                        .padding(3.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                        .align(Alignment.TopEnd)
                )
            }
        }
    }
}

private fun YearMonth.nomeMesFormatado(): String {
    val mesNome = this.month.getDisplayName(TextStyle.FULL, Locale("pt", "PT"))
    val mesCapitalizado = mesNome.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "PT")) else it.toString() }
    return "$mesCapitalizado ${this.year}"
}
