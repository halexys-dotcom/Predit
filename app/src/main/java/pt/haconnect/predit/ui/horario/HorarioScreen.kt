package pt.haconnect.predit.ui.horario

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.AusenciaRepository
import pt.haconnect.predit.data.repository.CicloJornadaRepository
import pt.haconnect.predit.data.repository.DiaRealRepository
import pt.haconnect.predit.data.repository.RotacaoRepository
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.abreviarPosto
import pt.haconnect.predit.domain.calc.duracaoMinutos
import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.ui.turnos.CelulaPosto
import pt.haconnect.predit.ui.turnos.CelulaTipoTurno
import pt.haconnect.predit.ui.turnos.FormatoCelula
import pt.haconnect.predit.ui.turnos.TextoSemQuebra
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HorarioScreen(
    modifier: Modifier = Modifier,
    onNavegarParaEditarDiaReal: (Long) -> Unit = {}
) {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val viewModel: HorarioViewModel = viewModel(
        factory = HorarioViewModel.Factory(
            diaRealRepository = DiaRealRepository(db.diaRealDao()),
            rotacaoRepository = RotacaoRepository(db.rotacaoDao()),
            tipoTurnoRepository = TipoTurnoRepository(db.tipoTurnoDao()),
            ausenciaRepository = AusenciaRepository(db.ausenciaDao()),
            planejamentoMesRepository = context.planejamentoMesRepository
        )
    )

    val conferenciaViewModel: ConferenciaViewModel = viewModel(
        factory = ConferenciaViewModel.Factory(
            diaRealRepository = DiaRealRepository(db.diaRealDao()),
            cicloJornadaRepository = context.cicloJornadaRepository
        )
    )

    val uiState by viewModel.uiState.collectAsState()
    val conferenciaUiState by conferenciaViewModel.uiState.collectAsState()
    var abaSelecionada by rememberSaveable { mutableStateOf(0) } // 0 = Mês, 1 = Conferência, 2 = Recibo

    val formatterData = remember { DateTimeFormatter.ofPattern("dd/MM") }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // 12e A.1 - sem TopAppBar "Horas": o separador inferior já identifica o ecrã e os
        // sub-separadores (Mês / Conferência) ficam no topo, com o mesmo respiro da Escala.
        topBar = {
            Column(
                modifier = Modifier.statusBarsPadding()
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                TabRow(selectedTabIndex = abaSelecionada) {
                    Tab(
                        selected = abaSelecionada == 0,
                        onClick = { abaSelecionada = 0 },
                        text = { Text("Mês", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    )
                    Tab(
                        selected = abaSelecionada == 1,
                        onClick = { abaSelecionada = 1 },
                        text = { Text("Conferência", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (abaSelecionada == 0) {
                // Aba Mês
                val nomeMes = uiState.anoMesAtual.month.getDisplayName(TextStyle.FULL, Locale("pt", "PT"))
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "PT")) else it.toString() }
                CabecalhoPeriodo(
                    titulo = "$nomeMes ${uiState.anoMesAtual.year}",
                    descricaoAnterior = "Mês anterior",
                    descricaoSeguinte = "Mês seguinte",
                    onAnterior = { viewModel.mesAnterior() },
                    onSeguinte = { viewModel.mesSeguinte() },
                    onHoje = { viewModel.irParaHoje() },
                    // O mesmo respiro que a Conferência: as setas ‹ › caem no mesmo x nos dois
                    // separadores (o padding da aba Conferência vem do Column que a envolve).
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )

                if (uiState.linhas.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Sem registos reais neste mês.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.linhas, key = { it.data.toEpochDay() }) { linha ->
                            val diaReal = linha.diaReal
                            val eFolga = linha.tipoTurno?.categoria == CategoriaTurno.FOLGA
                            if (diaReal != null) {
                                ElevatedCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onNavegarParaEditarDiaReal(linha.data.toEpochDay()) }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = linha.data.format(formatterData),
                                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = linha.data.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("pt", "PT")).uppercase(),
                                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.outline
                                                )
                                                val tipo = linha.tipoTurno
                                                val postoAbrev = abreviarPosto(linha.posto)
                                                if (tipo != null) {
                                                    if (postoAbrev != null) {
                                                        CelulaPosto(
                                                            texto = postoAbrev,
                                                            corTipo = Color(tipo.cor),
                                                            tamanho = 28.dp,
                                                            modifier = Modifier, // sem size: o widthIn define a pilula
                                                            formato = FormatoCelula.RETANGULAR
                                                        )
                                                    } else {
                                                        CelulaTipoTurno(tipo = tipo, tamanho = 28.dp, formato = FormatoCelula.RETANGULAR)
                                                    }
                                                } else {
                                                    Spacer(modifier = Modifier.size(28.dp))
                                                }
                                                Text(
                                                    text = if (eFolga) "—" else "${formatarHoraMin(diaReal.inicioMin)}–${formatarHoraMin(diaReal.fimMin)}",
                                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }

                                            val dur = if (eFolga) 0 else duracaoMinutos(diaReal.inicioMin, diaReal.fimMin, diaReal.pausaMin)
                                            Box(
                                                modifier = Modifier.widthIn(min = 56.dp),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                TextoSemQuebra(
                                                    texto = formatarHoraMin(dur),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }

                                        if (!eFolga && !diaReal.posto.isNullOrBlank()) {
                                            Text(
                                                text = diaReal.posto,
                                                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.outline,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Rodapé Mês
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val totais = uiState.totais
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Horas reais registadas", style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            Text(formatarHoraMin(totais.minutosReais), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(totais.rotuloPrevisto, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                if (totais.subtituloPrevisto != null) {
                                    Text(
                                        text = totais.subtituloPrevisto,
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                            Text(formatarHoraMin(totais.minutosPrevistos), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(totais.rotuloDiferenca, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            val dif = totais.diferencaMinutos
                            val sinal = if (dif >= 0) "+" else "-"
                            val absDif = abs(dif)
                            Text(
                                text = "$sinal${formatarHoraMin(absDif)}",
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (dif >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            } else {
                // Aba Conferência
                ConferenciaTabContent(
                    uiState = conferenciaUiState,
                    onSemestreAnterior = { conferenciaViewModel.semestreAnterior() },
                    onSemestreSeguinte = { conferenciaViewModel.semestreSeguinte() },
                    onHoje = { conferenciaViewModel.irParaHoje() },
                    onFecharSemestre = {
                        conferenciaViewModel.fecharSemestre { extras, saldo ->
                            val txtExtra = formatarHoraMin(extras)
                            val txtSaldo = if (saldo < 0) "−${formatarHoraMin(abs(saldo))}" else "00:00"
                            scope.launch {
                                snackbarHostState.showSnackbar("Semestre fechado. Extras pagos: $txtExtra. Défice limpo: $txtSaldo.")
                            }
                        }
                    },
                    onIrParaMes = { abaSelecionada = 0 }
                )
            }
        }
    }
}

@Composable
private fun ConferenciaTabContent(
    uiState: ConferenciaUiState,
    onSemestreAnterior: () -> Unit,
    onSemestreSeguinte: () -> Unit,
    onHoje: () -> Unit,
    onFecharSemestre: () -> Unit,
    onIrParaMes: () -> Unit
) {
    val (ano, semestre) = uiState.anoMesSelecionado
    // Uma decisão só para o ecrã: sem meses com horas reais não há mensagem nem números — ficam a
    // mensagem "Sem registos neste semestre" e o atalho para o Mês, centrados no espaço livre.
    // (Antes o painel de totais desenhava-se à mesma e mostrava −1039:54 de saldo contra zero horas.)
    val semRegistos = conferenciaSemRegistos(uiState.meses, uiState.estado)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header com navegação entre semestres — o mesmo composable da aba Mês, para as setas
        // caírem no mesmo x e o botão "Hoje" ser coerente entre os dois separadores.
        CabecalhoPeriodo(
            titulo = "${semestre}º Semestre $ano",
            descricaoAnterior = "Semestre anterior",
            descricaoSeguinte = "Semestre seguinte",
            onAnterior = onSemestreAnterior,
            onSeguinte = onSemestreSeguinte,
            onHoje = onHoje,
            modifier = Modifier.fillMaxWidth()
        )

        if (semRegistos) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Sem registos neste semestre",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.outline
                    )
                    OutlinedButton(onClick = onIrParaMes) {
                        Text("Ir para Horas → Mês")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(uiState.meses) { m ->
                    val yearMonth = try { YearMonth.parse(m.anoMes) } catch (_: Exception) { null }
                    val nomeMes = yearMonth?.month?.getDisplayName(TextStyle.FULL, Locale("pt", "PT"))
                        ?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "PT")) else it.toString() }
                        ?: m.anoMes

                    // Uma linha por mês: real · jornada · o que sobra (abate / pago / saldo)
                    val detalhe = when {
                        m.extraPagoMinutos > 0 && m.abateAoDeficeMinutos > 0 ->
                            "abate ${formatarHoraMin(m.abateAoDeficeMinutos)}  ·  +${formatarHoraMin(m.extraPagoMinutos)} pago"
                        m.extraPagoMinutos > 0 -> "+${formatarHoraMin(m.extraPagoMinutos)} pago"
                        m.abateAoDeficeMinutos > 0 -> "abate ${formatarHoraMin(m.abateAoDeficeMinutos)}"
                        m.saldoAcumuladoMinutos < 0 -> "saldo −${formatarHoraMin(abs(m.saldoAcumuladoMinutos))}"
                        else -> "00:00"
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Duas linhas, sem reticências: em cima o mês (negrito) e o valor principal
                        // ("real HH:MM") à direita; em baixo a jornada e o que sobra (abate / pago /
                        // saldo), pela mesma ordem e com os mesmos textos de antes. O cartão cresce
                        // conforme o conteúdo e, se um valor não couber, quebra em vez de cortar.
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$nomeMes $ano",
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                Text(
                                    text = "real ${formatarHoraMin(m.realMinutos)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = "jornada ${formatarHoraMin(m.jornadaMinutos)}  ·  $detalhe",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (uiState.estado == EstadoCiclo.ATIVO && uiState.podeFechar) {
            Button(
                onClick = onFecharSemestre,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Fechar semestre")
            }
        } else if (uiState.estado == EstadoCiclo.FECHADO && uiState.dataFecho != null) {
            val dfFecho = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            val dtFechoStr = Instant.ofEpochMilli(uiState.dataFecho)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(dfFecho)

            Text(
                text = "Fechado em $dtFechoStr",
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }

        // Rodapé Ciclo — só quando o semestre tem horas: num semestre sem registos não há nada para
        // somar (ver conferenciaSemRegistos, que é a mesma decisão da mensagem vazia).
        if (!semRegistos) {
            PainelTotaisCiclo(uiState)
        }
    }
}

/**
 * Ronda 2026-12-05 — o painel de totais do ciclo (Real total · Jornada ciclo · Extras pagos ·
 * Saldo final), extraído do `ConferenciaTabContent` para ter um dono só.
 *
 * Quem desenha decide se ele aparece: um semestre sem nenhum mês com horas reais não o mostra
 * ([conferenciaSemRegistos]) — os números não mudam, só deixam de aparecer quando não há nada de
 * onde saiam. A conta é a de sempre, lida do [ConferenciaUiState].
 */
@Composable
private fun PainelTotaisCiclo(uiState: ConferenciaUiState) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Real total", style = MaterialTheme.typography.bodyMedium)
                Text(formatarHoraMin(uiState.realTotalMinutos), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Jornada ciclo", style = MaterialTheme.typography.bodyMedium)
                Text(formatarHoraMin(uiState.jornadaTotalMinutos), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Extras pagos", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "+${formatarHoraMin(uiState.extrasPagosTotalMinutos)}",
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Saldo final", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    if (uiState.estado == EstadoCiclo.FECHADO && uiState.dataFecho != null && uiState.saldoFinalMinutos < 0) {
                        val dfFecho = DateTimeFormatter.ofPattern("dd/MM/yyyy")
                        val dtFechoStr = Instant.ofEpochMilli(uiState.dataFecho)
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                            .format(dfFecho)
                        Text(
                            text = "(limpo em $dtFechoStr)",
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    } else if (uiState.estado == EstadoCiclo.ATIVO && uiState.saldoFinalMinutos < 0) {
                        Text(
                            text = "(provisório)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                val txtSaldo = if (uiState.saldoFinalMinutos < 0) {
                    "−${formatarHoraMin(abs(uiState.saldoFinalMinutos))}"
                } else {
                    "00:00"
                }
                Text(
                    text = txtSaldo,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Ronda 2026-12-05 — cabeçalho de navegação partilhado pelas abas Mês e Conferência.
 *
 * Antes cada aba tinha o seu `Row` e o título era um `TextoSemQuebra` **sem peso**: um `Text`
 * sem `weight` pode pedir toda a largura que existe, por isso o "2º Semestre 2026" desenhava-se
 * por cima do botão "Hoje" (o "6" encostava ao contorno) e as setas ‹ › dos dois separadores não
 * caíam no mesmo x. Agora há um só sítio, com três garantias:
 *  - o título vive num `Box` com `weight(1f)` e 12 dp de folga do lado do botão, por isso nunca
 *    toca no botão "Hoje" nem nas setas (do lado da seta o próprio `IconButton` já deixa 12 dp
 *    livres entre a sua borda e o ícone);
 *  - se o título não couber a `titleMedium`, desce uma passada (`titleSmall`); só se ainda assim
 *    não couber é que o botão "Hoje" passa a ícone (área de toque de 48 dp e
 *    `contentDescription = "Hoje"`);
 *  - o título nunca é cortado com reticências: no limite quebra para a linha seguinte.
 */
@Composable
private fun CabecalhoPeriodo(
    titulo: String,
    descricaoAnterior: String,
    descricaoSeguinte: String,
    onAnterior: () -> Unit,
    onSeguinte: () -> Unit,
    onHoje: () -> Unit,
    modifier: Modifier = Modifier
) {
    val densidade = LocalDensity.current
    val medidor = rememberTextMeasurer()
    val estiloTitulo = MaterialTheme.typography.titleMedium
    val estiloTituloPequeno = MaterialTheme.typography.titleSmall
    val estiloHoje = MaterialTheme.typography.labelMedium

    BoxWithConstraints(modifier = modifier) {
        // Larguras em px: o que é fixo (setas, folga, botão) desconta-se do espaço da linha e o
        // que sobra é o que o título pode usar. A conta é feita com o texto medido a sério, com a
        // letra do sistema (`rememberTextMeasurer` já aplica o fontScale), em vez de tentar
        // adivinhar quantos caracteres cabem.
        val larguraTituloGrande = medidor.measure(
            text = titulo,
            style = estiloTitulo.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            softWrap = false
        ).size.width
        val larguraTituloPequeno = medidor.measure(
            text = titulo,
            style = estiloTituloPequeno.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            softWrap = false
        ).size.width
        val larguraTextoHoje = medidor.measure(
            text = "Hoje",
            style = estiloHoje,
            maxLines = 1,
            softWrap = false
        ).size.width

        val folgaPx = with(densidade) { FOLGA_HOJE.roundToPx() }
        val setasPx = with(densidade) { (TOQUE_CABECALHO * 2).roundToPx() }
        val botaoComTextoPx = maxOf(
            with(densidade) { LARGURA_MINIMA_BOTAO_HOJE.roundToPx() },
            with(densidade) { RESPIRO_BOTAO_HOJE.roundToPx() } + larguraTextoHoje
        )
        val botaoComoIconePx = with(densidade) { TOQUE_CABECALHO.roundToPx() }

        val disponivelComTextoPx = constraints.maxWidth - setasPx - folgaPx - botaoComTextoPx
        val disponivelComIconePx = constraints.maxWidth - setasPx - folgaPx - botaoComoIconePx

        val (estiloEscolhido, hojeSoIcone) = when {
            larguraTituloGrande <= disponivelComTextoPx -> estiloTitulo to false
            larguraTituloPequeno <= disponivelComTextoPx -> estiloTituloPequeno to false
            larguraTituloPequeno <= disponivelComIconePx -> estiloTituloPequeno to true
            // Último recurso: fica o texto pequeno com o "Hoje" em ícone e o título quebra em duas
            // linhas — nunca é cortado.
            else -> estiloTituloPequeno to true
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onAnterior) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = descricaoAnterior)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    // Folga garantida do lado do botão: o IconButton da seta já tem 12 dp livres
                    // entre a sua borda e o ícone, por isso só o lado direito precisa do respiro.
                    .padding(end = FOLGA_HOJE),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = titulo,
                    style = estiloEscolhido,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    softWrap = true
                )
            }

            if (hojeSoIcone) {
                IconButton(
                    onClick = onHoje,
                    modifier = Modifier.size(TOQUE_CABECALHO)
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = "Hoje", modifier = Modifier.size(20.dp))
                }
            } else {
                OutlinedButton(
                    onClick = onHoje,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Hoje", style = estiloHoje, maxLines = 1, softWrap = false)
                }
            }

            IconButton(onClick = onSeguinte) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = descricaoSeguinte)
            }
        }
    }
}

/** Folga horizontal mínima entre o título e o botão "Hoje" (12 dp). */
private val FOLGA_HOJE = 12.dp

/** Área de toque das setas e do "Hoje" quando passa a ícone: 48 dp. */
private val TOQUE_CABECALHO = 48.dp

/** Largura mínima do OutlinedButton (o mínimo do Material para um botão). */
private val LARGURA_MINIMA_BOTAO_HOJE = 58.dp

/** 6 + 16 + 2 + 6 dp: o que o botão "Hoje" gasta além da largura do próprio texto. */
private val RESPIRO_BOTAO_HOJE = 30.dp

