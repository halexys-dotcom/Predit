package pt.haconnect.predit.ui.escala

// ATENÇÃO: qualquer texto em espaço apertado deve ser TextoSemQuebra
// (maxLines = 1, softWrap = false). Já houve 6 bugs de quebra neste projeto:
// "Hoj/e", "TRABALH/O", "Calendári/o", "B/M", "Em/vigo/r", "08:/0/0".
// Exceção: notas e frases de texto livre podem quebrar entre palavras.

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
import pt.haconnect.predit.domain.calc.SelecaoDias
import pt.haconnect.predit.domain.calc.TIPO_ESCALA_PDF_MENSAL
import pt.haconnect.predit.domain.calc.abreviarPosto
import pt.haconnect.predit.domain.calc.alternarDia
import pt.haconnect.predit.domain.calc.avisoDeBateria
import pt.haconnect.predit.domain.calc.deveMostrarPedido
import pt.haconnect.predit.domain.calc.diasComTurnoNaEscala
import pt.haconnect.predit.domain.calc.diasSemAusencia
import pt.haconnect.predit.domain.calc.duracaoMinutos
import pt.haconnect.predit.domain.calc.entrarNaSelecao
import pt.haconnect.predit.domain.calc.escolherTituloDoMes
import pt.haconnect.predit.domain.calc.estenderSelecao
import pt.haconnect.predit.domain.calc.feriadosParaIntervalo
import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.calc.primeiroTipoAtivoDaCategoria
import pt.haconnect.predit.domain.calc.textoDasDatas
import pt.haconnect.predit.domain.calc.textoDiasComAusencia
import pt.haconnect.predit.domain.calc.textoFimDeSemanaDaSelecao
import pt.haconnect.predit.domain.calc.textoTurnoSubstituido
import pt.haconnect.predit.domain.calc.tituloCompletoDoMes
import pt.haconnect.predit.domain.calc.tituloDaSelecao
import pt.haconnect.predit.domain.calc.trocosSeguidos
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno
import pt.haconnect.predit.ui.notificacoes.AgendadorAvisos
import pt.haconnect.predit.ui.notificacoes.NotificationHelper
import pt.haconnect.predit.ui.turnos.CelulaTipoTurno
import pt.haconnect.predit.ui.turnos.TextoSemQuebra
import pt.haconnect.predit.ui.turnos.nomeFormatado
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EscalaScreen(
    modifier: Modifier = Modifier,
    onNavegarParaTurnos: () -> Unit = {},
    onNavegarParaImportarEscala: () -> Unit = {},
    onNavegarParaMarcarAusencia: (Long) -> Unit = {},
    onNavegarParaRegistoReal: (Long) -> Unit = {},
    onModoSelecaoMudou: (Boolean) -> Unit = {}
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

    // --- Modo de seleção de dias (fase 5 da 2.6) ---
    // Férias e baixas marcam-se em lote: escolhem-se dias com o dedo e o painel grava uma
    // ausência por troço de dias seguidos. A seleção atravessa meses (a grelha só mostra um),
    // por isso vive em epochDay e não se limpa ao mudar de mês; o saver guarda-a na rotação do
    // ecrã. O X do painel, o voltar do sistema, a marcação e o último dia tirado fecham o modo.
    //
    // O modo não é um estado à parte: existe enquanto houver dias escolhidos. Era um booleano
    // só para o botão «Selecionar» poder entrar no modo sem dias; sem botão, derivá-lo da
    // seleção garante por construção que nunca há «modo ligado sem dias» (barra escondida sem
    // nada para marcar) — tirar o último dia devolve a barra sem mais nenhuma condição.
    var selecao by rememberSaveable(stateSaver = SelecaoSaver) { mutableStateOf(SelecaoDias()) }
    val modoSelecao = selecao.dias.isNotEmpty()
    val snackbarHostState = remember { SnackbarHostState() }
    val escopoDoSnackbar = rememberCoroutineScope()
    val contextoDeMarcacao by viewModel.contextoDeMarcacao.collectAsState()

    val diasSelecionados = remember(selecao.dias) { selecao.dias.sorted() }
    // Dias que já têm ausência ficam de fora: marcar por cima esconderia um dos registos, porque
    // o calendário só mostra uma ausência por dia.
    val diasParaMarcar = remember(diasSelecionados, contextoDeMarcacao.ausencias) {
        diasSemAusencia(diasSelecionados, contextoDeMarcacao.ausencias)
    }
    val diasComAusenciaNaSelecao = diasSelecionados.size - diasParaMarcar.size
    val categoriasPorTipo = remember(contextoDeMarcacao.tiposTurno) {
        contextoDeMarcacao.tiposTurno.associate { it.id to it.categoria }
    }
    // A seleção pode atravessar o fim do ano: os feriados são os de todos os anos que ela abrange.
    val feriadosDaSelecao = remember(diasSelecionados) { feriadosDoIntervalo(diasSelecionados) }
    // Só os dias que vão ser marcados contam: o número explica o que a marcação vai substituir.
    val diasComTurno = remember(diasParaMarcar, contextoDeMarcacao.aplicacoes, categoriasPorTipo, feriadosDaSelecao) {
        diasComTurnoNaEscala(
            epochDays = diasParaMarcar,
            aplicacoes = contextoDeMarcacao.aplicacoes,
            categoriasPorTipo = categoriasPorTipo,
            feriados = feriadosDaSelecao
        )
    }
    // Quantos desses dias caem a sábado ou domingo. O tipo ainda não está escolhido — o painel
    // oferece férias e baixa —, por isso o número principal não lhes toca: é esta diferença entre
    // a contagem toda e a contagem sem fins de semana que a nota secundária explica, porque só as
    // férias deixam esses dias por gastar.
    val diasComTurnoAoFimDeSemana = remember(diasComTurno, diasParaMarcar, contextoDeMarcacao.aplicacoes, categoriasPorTipo, feriadosDaSelecao) {
        diasComTurno - diasComTurnoNaEscala(
            epochDays = diasParaMarcar,
            aplicacoes = contextoDeMarcacao.aplicacoes,
            categoriasPorTipo = categoriasPorTipo,
            feriados = feriadosDaSelecao,
            ignorarFimDeSemana = true
        )
    }
    // O primeiro tipo ativo de cada categoria, pela ordem do catálogo. Sem nenhum ativo não há
    // botão que grave: o painel diz o que falta.
    val tipoFerias = remember(contextoDeMarcacao.tiposTurno) {
        primeiroTipoAtivoDaCategoria(contextoDeMarcacao.tiposTurno, CategoriaTurno.FERIAS)
    }
    val tipoBaixa = remember(contextoDeMarcacao.tiposTurno) {
        primeiroTipoAtivoDaCategoria(contextoDeMarcacao.tiposTurno, CategoriaTurno.BAIXA)
    }

    // O painel existe exatamente enquanto o modo existe (o modo já implica pelo menos um dia). A
    // altura é medida no sítio (nunca fixa) e o calendário usa-a como espaço em baixo, para as
    // últimas semanas poderem deslizar por cima do painel em vez de ficarem debaixo dele.
    var alturaPainel by remember { mutableStateOf(0.dp) }
    var alturaGrelhaPx by remember { mutableStateOf(0) }
    // Largura da área da grelha: a hora da célula ("13:00") é medida uma vez contra a largura de
    // uma célula, não 42 vezes (uma por dia).
    var larguraGrelhaPx by remember { mutableStateOf(0) }
    val densidade = LocalDensity.current

    /** Fecha o modo de seleção: sem dias escolhidos, a barra inferior volta e o painel sai. */
    fun sairDoModoSelecao() {
        selecao = SelecaoDias()
    }

    /**
     * Grava um troço por cada grupo de dias seguidos, com o mesmo repositório do editor de
     * ausências, e oferece o "Desfazer" no snackbar — a operação é grande e um toque trocado
     * não pode obrigar a apagar ausência a ausência na lista.
     */
    fun marcarAusenciasEmLote(tipo: TipoTurno?, operacao: String) {
        if (tipo == null || diasParaMarcar.isEmpty()) return
        val trocos = trocosSeguidos(diasParaMarcar)
        val numDias = diasParaMarcar.size
        val mensagem = if (numDias == 1) "$operacao (1 dia)" else "$operacao ($numDias dias)"
        viewModel.marcarAusencias(tipo.id, trocos) { resultado ->
            when (resultado) {
                is ResultadoMarcacao.Sucesso -> {
                    sairDoModoSelecao()
                    // A ausência tira os turnos destes dias: os avisos deles saem.
                    AgendadorAvisos.reagendarEmSegundoPlano(context)
                    escopoDoSnackbar.launch {
                        val resposta = snackbarHostState.showSnackbar(
                            message = mensagem,
                            actionLabel = "Desfazer",
                            duration = SnackbarDuration.Long
                        )
                        if (resposta == SnackbarResult.ActionPerformed) {
                            viewModel.apagarAusencias(resultado.ids) {
                                AgendadorAvisos.reagendarEmSegundoPlano(context)
                                escopoDoSnackbar.launch {
                                    snackbarHostState.showSnackbar("Desfeito.")
                                }
                            }
                        }
                    }
                }

                ResultadoMarcacao.Falha -> {
                    escopoDoSnackbar.launch {
                        snackbarHostState.showSnackbar(
                            "Não foi possível marcar. Não ficou nada gravado."
                        )
                    }
                }
            }
        }
    }

    // Com o modo de seleção ligado, o voltar do sistema sai do modo em vez de sair do ecrã.
    BackHandler(enabled = modoSelecao) { sairDoModoSelecao() }

    // A barra inferior (Escala · Horário · Turnos · Mais) vive no Scaffold da navegação: avisa-se
    // quem a desenha para ela sair enquanto o modo está ligado — mesmo com zero dias escolhidos —
    // e voltar quando se sai («Cancelar», voltar do sistema, depois de marcar). Ao recriar a
    // atividade (rotação, morte do processo) o valor é reenviado a partir do estado guardado, e ao
    // sair do ecrã a barra volta sempre: nunca fica escondida num ecrã que não é este.
    LaunchedEffect(modoSelecao) { onModoSelecaoMudou(modoSelecao) }
    DisposableEffect(Unit) {
        onDispose { onModoSelecaoMudou(false) }
    }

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
        modifier = modifier,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                // Com o painel aberto o snackbar sobe acima dele — o painel encosta ao fundo e um
                // aviso de erro não pode ficar debaixo dos botões. Depois de marcar o painel já
                // saiu (e a barra voltou): o snackbar assenta acima da barra, como sempre.
                modifier = Modifier.padding(bottom = if (modoSelecao) alturaPainel else 0.dp)
            )
        },
        // Nenhum inset aqui: o Scaffold da navegação já aplica `systemBars` (é ele quem desenha a
        // barra inferior) e aplicá-los outra vez somava uma barra de estado inteira de espaço no
        // topo (~39 dp) e a altura da barra de gestos em baixo. No modo de seleção a barra
        // inferior sai do Scaffold de fora e o padding de baixo cai com ela; o inset do gesto é
        // respeitado dentro do painel, que é quem encosta ao rebordo do ecrã.
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Sem padding em cima (fase 5, ronda 7): a linha do mês encosta à barra de
                    // estado. O Scaffold de fora já aplica o inset do sistema (é ele que desenha a
                    // barra), por isso os 12 dp que aqui estavam eram um vão a mais entre o título
                    // e a barra — o título passou a "colar" nela. O ar que sobra do ecrã fica todo
                    // em baixo, na grelha, nunca dentro das células.
                    .padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 8.dp),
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
                        // 4 dp entre a linha do mês e as letras dos dias (8 dp com o padding de
                        // 4 dp das letras) — o vão da ronda 4, reposto na ronda 6: os 6 dp da ronda
                        // 5 afastavam o calendário do topo sem ganho nenhum.
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Cabeçalho com navegação de mês e centragem ótica perfeita:
                        // [reserva 36dp] [‹ Mês Ano ›] [Hoje 36dp]. A linha do mês é só isto: não
                        // há linha nenhuma entre ela e as letras dos dias da semana (fase 5,
                        // ronda 4) — o botão «Selecionar»/«Cancelar» saiu, e o modo entra e sai
                        // pelo próprio calendário e pelo X do painel.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Reserva de espaço à esquerda (36dp, a mesma largura do ícone "Hoje").
                            Spacer(modifier = Modifier.width(36.dp))

                            // Centro: [‹] [Mês Ano] [›] — cada seta com 48dp de toque e o título com
                            // a largura que sobra (TituloDoMes encolhe a letra em vez de cortar).
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                IconeNavegacaoMes(
                                    onClick = { viewModel.mesAnterior() },
                                    tamanho = 48.dp
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Mês anterior"
                                    )
                                }

                                TituloDoMes(
                                    mes = uiState.anoMesAtual,
                                    modifier = Modifier.weight(1f)
                                )

                                IconeNavegacaoMes(
                                    onClick = { viewModel.mesSeguinte() },
                                    tamanho = 48.dp
                                ) {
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

                        // Cabeçalho dos dias da semana (S T Q Q S S D), logo a seguir à linha do mês.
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

                        // Altura do conteúdo do dia (número + 2 dp + chip com a hora + folga): só o
                        // realce do dia escolhido é que se limita a ela — com as células da altura
                        // da grelha, o contorno de 2 dp esticado à célula inteira lia-se como uma
                        // barra vertical comprida. As faixas de feriado e de "hoje" ficam na célula
                        // toda, como na ronda 4.
                        val medidorDaCelula = rememberTextMeasurer()
                        val estiloDoNumero = estiloDoNumeroDoDia()
                        val alturaDoNumero = remember(estiloDoNumero, densidade) {
                            with(densidade) {
                                medidorDaCelula.measure(
                                    text = "30",
                                    style = estiloDoNumero
                                ).size.height.toDp()
                            }
                        }
                        // Fase 5, rondas 7 e 10 — a linha da hora, outra vez por baixo do chip. O
                        // corpo mede-se uma vez, contra a largura útil de uma célula (7 colunas, os
                        // vãos entre elas e o padding de 2 dp de cada lado), que é a largura de que a
                        // hora dispõe: "00:00" e "13:00" têm a mesma largura (os dígitos da Roboto
                        // têm todos o mesmo avanço), por isso a medida serve para todas as células.
                        // Se a letra do sistema estiver em "Maior" e o "HH:mm" não couber, encolhe-se
                        // a letra até caber — nunca se corta com "…".
                        val estiloDaLinhaDaHora = estiloDaLinhaDaHoraDoDia()
                        val corposDaLinhaDaHora = remember(estiloDaLinhaDaHora) {
                            generateSequence(CORPO_DA_HORA.value) { it - 0.5f }
                                .takeWhile { it >= CORPO_MINIMO_DA_HORA.value }
                                .toList()
                        }
                        val larguraDaCelula = with(densidade) {
                            if (larguraGrelhaPx <= 0) {
                                0.dp
                            } else {
                                (larguraGrelhaPx.toDp() - 2.dp * 6) / 7 - 2.dp * 2
                            }
                        }
                        val estiloDaHoraNaCelula = remember(
                            larguraDaCelula,
                            estiloDaLinhaDaHora,
                            densidade
                        ) {
                            val limite = with(densidade) { larguraDaCelula.roundToPx() }
                            val corpo = if (limite <= 0) {
                                CORPO_DA_HORA.value
                            } else {
                                corposDaLinhaDaHora.firstOrNull { corpoSp ->
                                    medidorDaCelula.measure(
                                        text = "00:00",
                                        style = estiloDaLinhaDaHora.copy(
                                            fontSize = corpoSp.sp,
                                            lineHeight = (corpoSp * 1.2f).sp
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        constraints = Constraints()
                                    ).size.width <= limite
                                } ?: CORPO_MINIMO_DA_HORA.value
                            }
                            estiloDaLinhaDaHora.copy(
                                fontSize = corpo.sp,
                                lineHeight = (corpo * 1.2f).sp
                            )
                        }
                        val alturaDaLinhaDaHora = remember(estiloDaHoraNaCelula, densidade) {
                            with(densidade) {
                                medidorDaCelula.measure(
                                    text = "00:00",
                                    style = estiloDaHoraNaCelula,
                                    maxLines = 1,
                                    softWrap = false,
                                    constraints = Constraints()
                                ).size.height.toDp()
                            }
                        }
                        // Altura das células (fase 5, ronda 6 — como na ronda 4): a área da grelha
                        // a dividir pelas semanas, com os vãos entre linhas descontados. As células
                        // voltam a ocupar a altura toda, por isso não fica faixa vazia entre a
                        // grelha e o cartão dos totais, e as 6 semanas continuam a caber.
                        //
                        // Fase 5, ronda 10 — a hora voltou a ser uma linha por baixo do chip, e a
                        // altura natural mínima da célula é a do pior caso (o dia com hora): o
                        // padding de 2 dp de cima, o número, os 2 dp antes do chip, o chip de 22 dp,
                        // o vão de 7,5 dp entre o chip e a hora ([ESPACO_ENTRE_CHIP_E_HORA]), a
                        // linha da hora e os 2 dp de baixo. As linhas da grelha
                        // nunca descem abaixo dela: se a área não der (ou a letra do sistema estiver
                        // em "Maior"), o mês desliza — o `precisaDeslizar` vê esta mesma altura e
                        // liga o deslize — em vez de cortar a hora.
                        val alturaNaturalDaCelula =
                            2.dp + alturaDoNumero + 2.dp + ALTURA_CHIP +
                                ESPACO_ENTRE_CHIP_E_HORA + alturaDaLinhaDaHora + 2.dp
                        val alturaDaLinha = with(densidade) {
                            val espacos = 2.dp * (semanas.size - 1).coerceAtLeast(0)
                            val daArea = if (semanas.isEmpty() || alturaGrelhaPx == 0) {
                                0.dp
                            } else {
                                ((alturaGrelhaPx.toDp() - espacos) / semanas.size)
                                    .coerceAtLeast(0.dp)
                            }
                            daArea.coerceAtLeast(alturaNaturalDaCelula)
                        }
                        // Só se desliza quando o conteúdo não cabe na área da grelha — as semanas
                        // mais o espaço do painel. Sem isto, em modo de seleção o mês deslizava
                        // mesmo a caber e a primeira semana ficava cortada a meio.
                        val precisaDeslizar = with(densidade) {
                            if (alturaGrelhaPx == 0) {
                                modoSelecao
                            } else {
                                val conteudo = alturaDaLinha * semanas.size +
                                    2.dp * (semanas.size - 1).coerceAtLeast(0) +
                                    (if (modoSelecao) alturaPainel else 0.dp)
                                conteudo > alturaGrelhaPx.toDp()
                            }
                        }
                        val deslocamentoDaGrelha = rememberScrollState()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .onSizeChanged {
                                    alturaGrelhaPx = it.height
                                    larguraGrelhaPx = it.width
                                }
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
                                }
                                // Com o painel aberto o mês cresce por baixo dele e tem de
                                // deslizar quando não cabe; quando cabe, não desliza (o mês
                                // fica inteiro, com o espaço a mais como ar em baixo).
                                .then(
                                    if (precisaDeslizar) {
                                        Modifier.verticalScroll(deslocamentoDaGrelha)
                                    } else {
                                        Modifier
                                    }
                                ),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            semanas.forEach { semana ->
                                key(semana.firstOrNull()?.data?.toEpochDay() ?: 0L) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(alturaDaLinha),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        semana.forEach { dia ->
                                            key(dia.data.toEpochDay()) {
                                                CelulaDiaCalendario(
                                                    dia = dia,
                                                    selecionado = modoSelecao &&
                                                        dia.data.toEpochDay() in selecao.dias,
                                                    alturaDoNumero = alturaDoNumero,
                                                    estiloDaLinhaDaHora = estiloDaHoraNaCelula,
                                                    alturaDaLinhaDaHora = alturaDaLinhaDaHora,
                                                    alturaDaCelula = alturaDaLinha,
                                                    onClick = {
                                                        if (modoSelecao) {
                                                            // No modo de seleção o toque junta ou tira o
                                                            // dia, e o dia tocado passa a ser a âncora.
                                                            // Tirar o último dia esvazia a seleção — e
                                                            // como o modo é derivado dela, sai sozinho:
                                                            // o painel fecha e a barra inferior volta.
                                                            selecao = alternarDia(selecao, dia.data.toEpochDay())
                                                        } else {
                                                            diaSelecionadoParaDetalhe = dia
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (modoSelecao) {
                                                            // Toque longo: intervalo da âncora até aqui.
                                                            selecao = estenderSelecao(selecao, dia.data.toEpochDay())
                                                        } else {
                                                            // Fora do modo, o toque longo é a única
                                                            // entrada: entra com este dia escolhido e
                                                            // fecha o detalhe do dia.
                                                            diaSelecionadoParaDetalhe = null
                                                            selecao = entrarNaSelecao(dia.data.toEpochDay())
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Espaço em baixo igual à altura medida do painel: é o que deixa
                            // levar as últimas semanas (28–31) para cima dele e poder tocá-las.
                            if (modoSelecao && alturaPainel > 0.dp) {
                                Spacer(modifier = Modifier.height(alturaPainel))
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

            // Painel da seleção: em baixo, encostado ao rebordo do ecrã (a barra inferior sai no
            // modo de seleção), por cima do rodapé dos totais e fora do calendário, para os dias
            // continuarem a poder ser tocados com o painel aberto. Altura = o conteúdo (o punho,
            // as linhas de texto e os dois botões), não uma folha que tapa o mês; a altura real é
            // comunicada ao calendário para ele abrir espaço em baixo.
            if (modoSelecao) {
                PainelSelecao(
                    selecao = selecao,
                    diasParaMarcar = diasParaMarcar,
                    diasComAusencia = diasComAusenciaNaSelecao,
                    diasComTurno = diasComTurno,
                    diasComTurnoAoFimDeSemana = diasComTurnoAoFimDeSemana,
                    tipoFerias = tipoFerias,
                    tipoBaixa = tipoBaixa,
                    onMarcarFerias = { marcarAusenciasEmLote(tipoFerias, "Férias marcadas") },
                    onMarcarBaixa = { marcarAusenciasEmLote(tipoBaixa, "Baixa marcada") },
                    onFechar = { sairDoModoSelecao() },
                    onAlturaMedida = { alturaPx ->
                        alturaPainel = with(densidade) { alturaPx.toDp() }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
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
                        val diaSemana = dia.data.dayOfWeek
                            .getDisplayName(java.time.format.TextStyle.FULL, Locale("pt", "PT"))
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

                        // Só quando havia mesmo um turno de trabalho para substituir, e sem
                        // repetir o nome entre parênteses quando a abreviatura é a mesma palavra
                        // (ver textoTurnoSubstituido): uma baixa num dia de folga dizia
                        // "Turno projetado substituído: Folga (Folga)".
                        val textoSubstituido = textoTurnoSubstituido(dia.tipoTurnoProjetado)
                        if (dia.ausencia != null && textoSubstituido != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = textoSubstituido,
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
 * Altura do chip do dia: 22 dp, a da referência (Ausencias, painel "DEPOIS"). É uma medida de
 * espaço, não de letra — não cresce com o tamanho de letra do sistema, para o chip não engolir a
 * célula com a letra "Maior".
 */
private val ALTURA_CHIP = 22.dp

/**
 * Folga entre o conteúdo do dia (número + chip de 22 dp + vão + linha da hora) e as bordas do realce
 * do dia escolhido. A célula tem a altura que a grelha lhe dá (fase 5, ronda 6, como na ronda 4), mas
 * o contorno de 2 dp não se estica com ela: 8 dp de canto e a altura do conteúdo, para não ler como
 * uma barra vertical.
 */
private val FOLGA_DO_CONTEUDO = 6.dp

/**
 * Estilo do número do dia dentro da célula (11 sp, o tamanho de sempre). Existe para a célula e a
 * medição da altura do conteúdo usarem exatamente o mesmo estilo — se divergissem, a célula podia
 * ficar mais baixa do que o número com a letra "Maior".
 */
@Composable
private fun estiloDoNumeroDoDia() = MaterialTheme.typography.labelSmall.copy(
    fontSize = 11.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false)
)

/**
 * Corpo da hora por baixo do chip (fase 5, rondas 7 e 10 — o desenho da ronda 8): 11 sp, o
 * `labelSmall` em peso normal, a mesma letra pequena do número do dia, para a hora ser o detalhe e
 * não competir com o chip. É o ponto de partida: se "HH:mm" não couber na largura útil da célula,
 * desce até [CORPO_MINIMO_DA_HORA].
 */
private val CORPO_DA_HORA = 11.sp

/**
 * Piso do auto-encolher da hora: 7 sp. A hora nunca é cortada com "…" nem quebrada em duas linhas —
 * a 11 sp, com a letra do sistema em "Maior" (1,3×), ainda cabe nos ~44 dp úteis da célula; o piso só
 * serve para um ecrã mais estreito ou uma letra ainda maior.
 */
private val CORPO_MINIMO_DA_HORA = 7.sp

/**
 * Vão entre o chip e a linha da hora (fase 5, rondas 7 e 10 — o da ronda 8, agora mais afastado): 7,5
 * dp. São os 2,5 dp de sempre mais 5 dp, para a hora não ficar colada ao fundo do chip. É o mesmo vão
 * em todos os meses (4, 5 e 6 semanas) e em todos os dias que têm hora, feriados incluídos — o que
 * muda de mês para mês é só a altura da célula, que continua a ser a da grelha. Só existe nos dias
 * que têm hora; nos outros não se reserva espaço nenhum.
 */
private val ESPACO_ENTRE_CHIP_E_HORA = 7.5.dp

/** Marca estável da linha da hora na célula, para os testes de UI a encontrarem. */
private const val TAG_DA_HORA_NA_CELULA = "hora-celula-dia"

/**
 * Estilo da linha da hora, por baixo do chip: o `labelSmall` do tema no corpo da hora (11 sp, ronda
 * 10 — o da ronda 8) em peso normal, numa linha só, sem o espaço extra da fonte
 * (`includeFontPadding = false`) e com a altura de linha a 1,2 × o corpo. É a letra pequena do número
 * do dia, mais leve do que o texto do turno (10/9/7,5 sp a negrito), para a hora ser o detalhe e não
 * competir com o chip. Quem desenha a hora e quem mede a altura do conteúdo usam este mesmo estilo —
 * se divergissem, o realce do dia escolhido e a altura natural da célula ficavam errados.
 */
@Composable
private fun estiloDaLinhaDaHoraDoDia() = MaterialTheme.typography.labelSmall.copy(
    fontSize = CORPO_DA_HORA,
    lineHeight = CORPO_DA_HORA * 1.2f,
    fontWeight = FontWeight.Normal,
    letterSpacing = 0.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false)
)

/**
 * Fase 12c B.1 — chip largo da célula do calendário (estilo Supershift): ocupa a largura da célula
 * em vez de ser um círculo. O chip nunca é azul: a cor é sempre a do tipo de turno. O "hoje" marca-se
 * no fundo da célula e na data a negrito — nunca no chip, que ficava branco e escondia a cor do tipo
 * (uma folga ou umas férias de hoje liam-se como um dia sem tipo).
 *
 * Fase 5, ronda 10 — o chip voltou a ser o de uma linha só (o desenho da ronda 8): a caixa de
 * [ALTURA_CHIP] (22 dp) com o texto do turno ([texto]) centrado, e nada mais. A hora de entrada é uma
 * linha à parte, por baixo do chip (ver `CelulaDiaCalendario`), e não entra nesta caixa — por isso o
 * chip nunca cresce e os dias sem hora e com hora ficam com a mesma altura de chip.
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
            .height(ALTURA_CHIP)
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
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                letterSpacing = (-0.3).sp
            )
        )
    }
}

/**
 * 12c A.2 — IconButton compacto para a barra de navegação do mês.
 * O Modifier.size() sozinho não chega: o Material3 impõe 48dp de área mínima de toque
 * (minimumInteractiveComponentSize). O mínimo é baixado para [tamanho], de modo a que a barra do
 * mês meça o que se pede em vez de 48dp sempre.
 *
 * As setas ‹ › usam o tamanho de omissão do Material (48dp), que é o mínimo que a fase 5 exige
 * para o dedo; o "Hoje" continua nos 36dp de sempre (12c A.2), porque é um atalho e não a
 * navegação principal.
 */
@Composable
private fun IconeNavegacaoMes(
    onClick: () -> Unit,
    tamanho: Dp = 36.dp,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides tamanho) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(tamanho)
        ) {
            content()
        }
    }
}

/**
 * Corpo-base do título do mês: os 30 sp da referência do Hugo (fase 5, ronda 6) **menos 2 %** — a
 * ronda 8 pediu a redução à letra do título, e a conta fica à vista para não se perder a origem dos
 * 29,4 sp: 30 × 0,98.
 *
 * Neste ecrã (1256 px a 3,5×) a palavra "Dezembro" mede 363 px a 22 sp; para os ~39 % da largura do
 * ecrã (≈490 px, ou ≈140 dp) eram precisos 30 sp, agora 29,4 sp. Se "Mês Ano" não couber entre as
 * setas, o título desce de 1 em 1 sp, nunca abaixo de [CORPO_MINIMO_DO_TITULO].
 */
private val CORPO_DO_TITULO = 30.sp * 0.98f

/**
 * Piso do auto-reduzir do título: 22 sp — o corpo do título das rondas anteriores (na 2.5.1 era
 * `titleMedium` 16 sp a negrito, que deixava o mês sem destaque nenhum). Só um mês comprido com a
 * letra do sistema em "Maior" é que desce até aqui.
 */
private val CORPO_MINIMO_DO_TITULO = 22.sp

/**
 * Título "Mês Ano" da barra do calendário: uma só linha, **sem reticências**.
 *
 * Fase 5, ronda 6: o título da referência do Hugo — fonte do sistema (`FontFamily.Default`: Roboto
 * neste telemóvel, HONOR Sans nos HONOR) a **negrito**, sem família decorativa, num corpo que dá à
 * palavra "Dezembro" sozinha ~39 % da largura do ecrã. A 22 sp essa palavra media 363 px neste ecrã
 * (1256 px); para os ≈490 px eram 30 sp, agora 29,4 sp ([CORPO_DO_TITULO]).
 *
 * Fase 5, ronda 7 — a ordem de sacrifício passou a ser: primeiro **encurta-se o nome** (por extenso
 * → 5 letras → 3 letras, a escada do `escolherTituloDoMes`), e só no último degrau se **baixa a
 * letra** (de 1 em 1 sp, nunca abaixo dos 22 sp — [CORPO_MINIMO_DO_TITULO]). Na ronda 6 era ao
 * contrário: "Setembro 2026" descia a 22 sp para caber, quando "Set 2026" cabe nos 30 sp. O nome
 * completo continua a ler-se pelo TalkBack, que é quem ouve a descrição de acessibilidade; o que se
 * vê é que pode estar abreviado. Reticências, nunca.
 */
@Composable
private fun TituloDoMes(mes: YearMonth, modifier: Modifier = Modifier) {
    val medidor = rememberTextMeasurer()
    val estiloBase = MaterialTheme.typography.titleLarge.copy(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = CORPO_DO_TITULO,
        // 1,2 × o corpo: o `titleLarge` traz 28 sp de altura de linha, que a 30 sp apertava o texto.
        lineHeight = CORPO_DO_TITULO * 1.2f,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    // Do corpo-base para baixo, de 1 em 1 sp, até ao piso de 22 sp. O piso entra na lista tal e
    // qual (fase 5, ronda 8): com o corpo-base em 29,4 sp a descida pararia nos 22,4 sp, e o piso
    // documentado deixava de ser o que aqui está.
    val corposPossiveis = remember(estiloBase) {
        generateSequence(CORPO_DO_TITULO.value) { it - 1f }
            .takeWhile { it > CORPO_MINIMO_DO_TITULO.value }
            .toList() + CORPO_MINIMO_DO_TITULO.value
    }
    // O que o TalkBack lê é sempre o mês por extenso ("Dezembro 2026"), mesmo quando o ecrã só
    // consegue mostrar "Dez 2026".
    val descricaoParaOLeitorDeEcra = remember(mes) { tituloCompletoDoMes(mes.month, mes.year) }

    BoxWithConstraints(modifier = modifier) {
        val larguraDisponivel = constraints.maxWidth

        // Mede [texto] com [estilo] na largura que a linha do mês tem entre as duas setas.
        fun cabe(texto: String, estilo: TextStyle): Boolean = medidor.measure(
            text = texto,
            style = estilo,
            maxLines = 1,
            softWrap = false,
            constraints = Constraints()
        ).size.width <= larguraDisponivel

        // 1.º — a escada do nome, ainda com o corpo da referência: por extenso → 5 → 3 letras.
        val escolha = remember(mes, larguraDisponivel, estiloBase) {
            escolherTituloDoMes(mes.month, mes.year) { texto -> cabe(texto, estiloBase) }
        }
        // 2.º — e só no último degrau do nome: a letra desce até caber, sem passar dos 22 sp.
        val estilo = remember(escolha, larguraDisponivel, estiloBase) {
            val corpo = corposPossiveis.firstOrNull { corpoSp ->
                cabe(
                    escolha.texto,
                    estiloBase.copy(fontSize = corpoSp.sp, lineHeight = (corpoSp * 1.2f).sp)
                )
            } ?: corposPossiveis.last()
            estiloBase.copy(fontSize = corpo.sp, lineHeight = (corpo * 1.2f).sp)
        }

        Text(
            text = escolha.texto,
            style = estilo,
            maxLines = 1,
            softWrap = false,
            // Sem reticências (fase 5, ronda 7): no pior caso o texto é cortado a direito.
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                // O que o TalkBack lê é o mês por extenso ("Dezembro 2026"), mesmo quando o ecrã
                // só consegue mostrar "Dez 2026". O texto visível sai do nó para não ser lido
                // duas vezes (primeiro o nome completo, depois a abreviatura).
                .clearAndSetSemantics { contentDescription = descricaoParaOLeitorDeEcra }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CelulaDiaCalendario(
    dia: DiaMesEscala,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selecionado: Boolean,
    alturaDoNumero: Dp,
    estiloDaLinhaDaHora: TextStyle,
    alturaDaLinhaDaHora: Dp,
    alturaDaCelula: Dp,
    modifier: Modifier = Modifier
) {
    val alpha = if (dia.pertenceAoMesAtual) 1f else 0.38f
    val tipoChip = dia.tipoTurnoChip
    val ehModoEscuro = isSystemInDarkTheme()
    // Fase 5, rondas 8 e 10 — a hora de entrada é uma linha **por baixo** do chip do dia. Vem do
    // `DiaMesEscala` já decidida (registo real com horas → turno efetivo → nada): a regra é pura e
    // vive no domínio (`horaDeEntradaNaCelula`), e a categoria do registo real só se conhece lá
    // onde os tipos estão mapeados. Só aparece quando há chip (sem turno no dia, não há hora a
    // mostrar). Fora do mês desenhado, o `alpha` da célula esbate o número e a hora por igual.
    val horaDoDia = if (tipoChip != null) dia.horaDeEntrada else null
    // Precedência: feriado (azul no fundo da célula) > hoje > surface. O dia escolhido não pinta a
    // célula: o fundo dele é o do realce, por cima desta cor.
    // 13c C — o realce do "hoje" tem de se ver nos dois temas: branco translúcido no escuro (como
    // estava) e cinza no claro, onde o branco quase não se distinguia do fundo.
    val corDoFundoDaCelula = when {
        dia.ehFeriado -> Color(0xFF2196F3).copy(alpha = 0.20f)
        dia.ehHoje -> if (ehModoEscuro) {
            Color.White.copy(alpha = 0.15f)
        } else {
            Color.Gray.copy(alpha = 0.35f)
        }
        else -> MaterialTheme.colorScheme.surface
    }
    // A cor do chip é a do tipo, tal e qual como está no catálogo (cores da app), também no dia de
    // hoje: o realce do "hoje" fica no fundo da célula. Tipos desativados em cinza (12e D).
    val corDoChip = tipoChip?.let { if (it.ativo) Color(it.cor) else Color(0xFF546E7A) }
    // Cor do texto do chip: a que se lê sobre a cor do tipo (preto ou branco, por contraste).
    val corDoTextoDoChip = corDoChip?.let { cor ->
        if (cor.luminance() > 0.55f) Color.Black else Color.White
    }
    // Fase 5, ronda 10 — a hora por baixo do chip não tem cor própria: usa exatamente a mesma cor do
    // número do dia desta célula (o `primary` no dia de hoje, o `onSurface` nos restantes). Não há
    // aclaramento nem cor nova; o esbatimento dos dias fora do mês vem do `alpha` da célula, que
    // abrange o número e a hora por igual.
    val corDoNumero = if (dia.ehHoje) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    // Fase 5, rondas 6 e 10 — a célula volta a ter a altura da grelha (a área a dividir pelas semanas),
    // mas o realce do dia escolhido não a acompanha: fica só da altura do conteúdo (número + chip de
    // 22 dp + vão de 7,5 dp + linha da hora + 6 dp), senão o contorno de 2 dp esticado lia-se como
    // uma barra vertical comprida. As faixas de feriado e de "hoje" continuam a encher a célula, como
    // na ronda 4.
    val cantosDaCelula = RoundedCornerShape(8.dp)
    val alturaDoConteudoDoRealce = 2.dp + alturaDoNumero +
        (if (tipoChip != null) 2.dp + ALTURA_CHIP else 0.dp) +
        (if (horaDoDia != null) ESPACO_ENTRE_CHIP_E_HORA + alturaDaLinhaDaHora else 0.dp) +
        FOLGA_DO_CONTEUDO
    // Nos meses de 6 semanas a célula é mais baixa do que o conteúdo mais a margem de 6 dp: aí o
    // realce encolhe até à altura da célula, para o contorno de 2 dp nunca ficar fora dela (nem
    // cortado pela `Surface`). Nos meses de 4 e 5 semanas o conteúdo mais a margem cabe na célula e
    // o realce fica exatamente como sempre foi, a abraçar o chip e a hora.
    val alturaDoRealce = if (alturaDaCelula > 0.dp) {
        alturaDoConteudoDoRealce.coerceAtMost(alturaDaCelula)
    } else {
        alturaDoConteudoDoRealce
    }
    // O par da maqueta é fundo azul-marinho escuro + contorno azul claro. O `primaryContainer` do
    // tema dinâmico deste telemóvel é um azul *claro*: usado como fundo, engolia o contorno (que é
    // o `primary`, da mesma família) e o número do dia. O equivalente do tema que dá o fundo escuro
    // é o próprio `primary` diluído sobre o fundo da célula — e o contorno continua a ser o
    // `primary`: no escuro fica o par da maqueta, no claro fica o par invertido e igualmente legível.
    val fundoDoDiaEscolhido = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)

    Surface(
        // Fundo da célula: feriado (azul) > hoje > surface — a precedência vive na
        // `corDoFundoDaCelula`. O dia escolhido já não pinta a célula: o fundo dele é o do realce,
        // por cima desta cor.
        color = corDoFundoDaCelula,
        shape = cantosDaCelula,
        modifier = modifier
            .alpha(alpha)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Realce do dia escolhido: fundo e contorno dos dois com 8 dp de canto e a altura do
            // conteúdo. É o primeiro filho do Box, por isso fica atrás do número e do chip.
            if (selecionado) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(alturaDoRealce)
                        .background(fundoDoDiaEscolhido, cantosDaCelula)
                        .border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = cantosDaCelula
                        )
                )
            }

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
                    style = estiloDoNumeroDoDia(),
                    fontWeight = if (dia.ehHoje) FontWeight.Bold else FontWeight.Normal,
                    color = corDoNumero
                )

                if (tipoChip != null && corDoChip != null && corDoTextoDoChip != null) {
                    // Se há ausência marcada, o posto do PDF é irrelevante — a ausência
                    // substitui o turno projetado e o chip deve mostrar o tipo da ausência.
                    val textoPosto = if (dia.ausencia == null) abreviarPosto(dia.diaReal?.posto) else null
                    val textoChip = textoPosto ?: tipoChip.abreviatura
                    Spacer(modifier = Modifier.height(2.dp))
                    // Fase 5, ronda 10 — o chip de uma linha de sempre (22 dp) e, quando o dia tem
                    // hora de entrada, a linha da hora por baixo dele: 7,5 dp de vão, centrada, da
                    // cor do número do dia e com o auto-encolher de sempre. Sem hora não se reserva
                    // espaço nenhum.
                    ChipDiaCalendario(
                        texto = textoChip,
                        corFundo = corDoChip,
                        corTexto = corDoTextoDoChip
                    )
                    if (horaDoDia != null) {
                        Spacer(modifier = Modifier.height(ESPACO_ENTRE_CHIP_E_HORA))
                        Text(
                            text = horaDoDia,
                            maxLines = 1,
                            softWrap = false,
                            // Sem "…": o corpo da hora desce até caber na largura útil da célula
                            // (ver [estiloDaLinhaDaHoraDoDia] e o auto-encolher da grelha), nunca
                            // é cortada.
                            overflow = TextOverflow.Clip,
                            color = corDoNumero,
                            textAlign = TextAlign.Center,
                            style = estiloDaLinhaDaHora,
                            modifier = Modifier.testTag(TAG_DA_HORA_NA_CELULA)
                        )
                    }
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

/**
 * Feriados nacionais de todos os anos que a lista de dias abrange.
 *
 * A seleção pode atravessar o fim do ano (30 de dezembro a 2 de janeiro), por isso a união cobre
 * o ano do primeiro e o do último dia — a união por ano vive em [feriadosParaIntervalo], a mesma
 * que a grelha da Escala usa. Só nacionais: o municipal é do contrato e o painel não o tem à mão
 * — a diferença é de um dia, no máximo, na contagem "com turno na escala".
 */
private fun feriadosDoIntervalo(epochDays: List<Long>): Set<Long> {
    if (epochDays.isEmpty()) return emptySet()
    return feriadosParaIntervalo(
        inicio = LocalDate.ofEpochDay(epochDays.min()),
        fim = LocalDate.ofEpochDay(epochDays.max())
    )
}

/**
 * Painel do modo de seleção: quantos dias estão escolhidos, quais são (por extenso), quantos
 * ficam de fora por já terem ausência, quantos dos que contam caem ao fim de semana, e os dois
 * botões que gravam — férias ou baixa.
 *
 * Fica encostado ao fundo do ecrã (no modo de seleção a barra inferior sai), por cima do rodapé
 * dos totais mas sem tapar o calendário: os dias continuam a poder ser tocados com o painel
 * aberto, e é isso que deixa emendar a seleção depois de a começar. O fundo do painel vai até ao
 * rebordo do ecrã; só o conteúdo respeita o inset da barra de gestos, para não ficar debaixo dela.
 * A altura é a do conteúdo, não uma folha inteira, e é comunicada ao calendário ([onAlturaMedida])
 * para ele abrir em baixo o espaço que o painel ocupa.
 *
 * O X do título fecha o modo ([onFechar]): com a saída pelo botão do sistema e pelo último dia
 * tirado, é a terceira porta de saída — e a única visível, já que a linha do «Selecionar» saiu.
 *
 * Fase 5, ronda 5: os vãos são apertados um a um (título→datas 2 dp, datas→botões 12 dp,
 * botões→dica 8 dp) em vez de um `spacedBy(8.dp)` global, para o painel ocupar menos altura sem
 * mexer nos textos nem nos 52 dp dos botões.
 */
@Composable
private fun PainelSelecao(
    selecao: SelecaoDias,
    diasParaMarcar: List<Long>,
    diasComAusencia: Int,
    diasComTurno: Int,
    /** Dias de trabalho da seleção que caem a sábado ou domingo (só as férias os não gastam). */
    diasComTurnoAoFimDeSemana: Int,
    tipoFerias: TipoTurno?,
    tipoBaixa: TipoTurno?,
    onMarcarFerias: () -> Unit,
    onMarcarBaixa: () -> Unit,
    onFechar: () -> Unit,
    onAlturaMedida: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val podeMarcar = diasParaMarcar.isNotEmpty()

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onAlturaMedida(it.height) }
    ) {
        Column(
            modifier = Modifier
                // O fundo do painel vai até à margem do ecrã; o inset da barra de gestos fica por
                // dentro, para o texto e os botões não caírem debaixo do gesto do sistema.
                .navigationBarsPadding()
                // Espaçamentos explícitos (fase 5, ronda 5): o painel ocupava ~34% do ecrã. Com o
                // `spacedBy(8.dp)` global eram oito vãos de 8 dp a somar; agora cada distância é a
                // pedida — título→datas 2 dp, datas→botões 12 dp, botões→dica 8 dp — sem mexer nos
                // textos nem nos 52 dp dos botões. Os dois paddings verticais também desceram —
                // é a única folga do painel que não está fixada pelos vãos entre os elementos.
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp)
        ) {
            // Punho decorativo do topo da folha (maqueta: 40 x 4dp), como nas folhas do
            // Material: não faz nada — o painel mede o conteúdo, não se arrasta.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Título e fechar na mesma linha, com 48 dp por causa do X. À esquerda leva um
            // contrapeso do mesmo tamanho: assim o título (centrado por TextoSemQuebra) fica
            // exatamente onde estava, a meio do painel, em vez de fugir para a esquerda.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.size(48.dp))

                TextoSemQuebra(
                    texto = tituloDaSelecao(selecao.dias.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onFechar,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancelar seleção"
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Datas e contagem: quebram entre palavras (é texto corrido, não um espaço apertado).
            Text(
                text = "${textoDasDatas(selecao.dias)} · $diasComTurno com turno na escala",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Nota dos fins de semana logo por baixo do número que explica: os dias de trabalho
            // que caem a sábado ou domingo contam na linha de cima mas as férias não os gastam.
            textoFimDeSemanaDaSelecao(diasComTurnoAoFimDeSemana)?.let { texto ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = texto,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (diasComAusencia > 0) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = textoDiasComAusencia(diasComAusencia),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (tipoFerias == null && tipoBaixa == null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Não há tipos de férias nem de baixa ativos. Cria-os em Turnos para " +
                        "poderes marcar dias.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BotaoMarcarAusencia(
                    texto = "Marcar férias",
                    tipo = tipoFerias,
                    habilitado = podeMarcar,
                    onClick = onMarcarFerias,
                    modifier = Modifier.weight(1f)
                )
                BotaoMarcarAusencia(
                    texto = "Marcar baixa",
                    tipo = tipoBaixa,
                    habilitado = podeMarcar,
                    onClick = onMarcarBaixa,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Toca nos dias para juntar ou tirar. Mantém premido para estender.",
                style = MaterialTheme.typography.bodySmall.copy(
                    // Reparte as palavras pelas linhas em vez de deixar uma sozinha na última —
                    // com a letra do sistema maior, a frase passa a três linhas.
                    lineBreak = LineBreak.Heading
                ),
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

/**
 * Botão de marcação: fundo com a cor do tipo ativo da categoria (a mesma que o chip do dia
 * usaria) e texto na cor de contraste dos chips do calendário. Retângulo de cantos arredondados
 * (14dp, como na maqueta — não é pílula), nunca abaixo de 52dp de altura: com a letra "Maior" o
 * "Marcar férias" passa a duas linhas.
 */
@Composable
private fun BotaoMarcarAusencia(
    texto: String,
    tipo: TipoTurno?,
    habilitado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val corFundo = tipo?.let { Color(it.cor) } ?: MaterialTheme.colorScheme.surface
    val corTexto = if (corFundo.luminance() > 0.55f) Color.Black else Color.White

    Button(
        onClick = onClick,
        enabled = tipo != null && habilitado,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = corFundo,
            contentColor = corTexto,
            disabledContainerColor = corFundo.copy(alpha = 0.38f),
            disabledContentColor = corTexto.copy(alpha = 0.55f)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
