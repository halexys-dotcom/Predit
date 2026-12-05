package pt.haconnect.predit.ui.importacao

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.prefs.CodigosAusenciaStore
import pt.haconnect.predit.data.repository.AusenciaRepository
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.data.repository.DiaRealRepository
import pt.haconnect.predit.data.repository.RotacaoRepository
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.calc.tipoComEstasHoras
import pt.haconnect.predit.domain.importacao.PlanoImportado
import pt.haconnect.predit.domain.model.TipoTurno
import pt.haconnect.predit.ui.turnos.TextoSemQuebra
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * A importação da escala — a página do portal (`.mht`) e os PDFs antigos.
 *
 * A página do portal é o caminho principal: é o que a empresa publica e o que se obtém no telemóvel
 * em dois toques, sem OCR e sem adivinhar glifos. O PDF fica para os planeamentos antigos, e só
 * para os que tenham camada de texto.
 *
 * Há **um** seletor de ficheiros: o utilizador não tem de saber em que formato guardou a escala — o
 * tipo decide-se pelos primeiros bytes ([pt.haconnect.predit.domain.importacao.detetarTipoFicheiro])
 * e cada caminho segue o leitor de sempre.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportacaoScreen(
    onVoltar: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as PreditApplication
    val db = app.database
    val codigosStore = remember(app) { CodigosAusenciaStore(app) }

    val viewModel: ImportacaoViewModel = viewModel(
        factory = ImportacaoViewModel.Factory(
            application = app,
            diaRealRepository = DiaRealRepository(db.diaRealDao()),
            planejamentoMesRepository = app.planejamentoMesRepository,
            tipoTurnoRepository = TipoTurnoRepository(db.tipoTurnoDao()),
            ausenciaRepository = AusenciaRepository(db.ausenciaDao()),
            rotacaoRepository = RotacaoRepository(db.rotacaoDao()),
            contratoRepository = ContratoRepository(db.contratoDao()),
            codigosAusenciaStore = codigosStore
        )
    )

    val uiState by viewModel.uiState.collectAsState()

    // Um seletor só, com `*/*`: o `.mht` não se filtra por MIME — cada gestor de ficheiros do
    // telemóvel identifica-o à sua maneira (`multipart/related`, `message/rfc822`,
    // `application/x-mimearchive`, ou nada) e um filtro deixava o ficheiro invisível no seletor. O
    // tipo decide-se depois, pelos primeiros bytes, dentro do ViewModel; quem valida o conteúdo é o
    // LeitorMhtml.
    val seletorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.escolherFicheiro(uri)
    }

    val escolherFicheiro = { seletorLauncher.launch(arrayOf("*/*")) }

    val formatterData = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }

    val plano: PlanoImportado? = uiState.plano
    val ehPortal = uiState.modo == ModoImportacao.PORTAL
    val podeImportar = when {
        ehPortal -> uiState.numDiasMarcados > 0
        else -> plano != null &&
            plano.mesReferencia != null &&
            plano.dias.isNotEmpty() &&
            plano.avisos.none { it.contains("Ano não detetado", ignoreCase = true) }
    }
    val textoBotaoImportar = when {
        !ehPortal -> "Importar"
        uiState.numDiasMarcados == 1 -> "Importar 1 dia"
        else -> "Importar ${uiState.numDiasMarcados} dias"
    }

    // "Já há um ficheiro no ecrã" — a carregar, em revisão ou em plano. O que o ecrã pede muda por
    // completo: antes de haver ficheiro são os três passos e o botão "Escolher ficheiro"; depois há
    // um ficheiro para trocar e um fluxo para cancelar ou confirmar.
    //
    // O erro não conta como ficheiro: um ficheiro que não serve deixa o ecrã sem nada para importar,
    // e "Importar 0 dias" desativado não é uma informação — é um botão morto. O erro volta a pedir o
    // ficheiro, com a mesma barra do ecrã inicial.
    val temFicheiro = uiState.aCarregar || uiState.nomeFicheiro != null

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier,
        topBar = {
            TopAppBar(
                // Fase 18d: 16 sp sem bold — todas as barras da app com o mesmo tamanho visual
                // (sem isto o título herdava o default do Material, 22 sp).
                title = {
                    Text(
                        text = "Importar escala",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        // Os botões vivem no `bottomBar` e não no fim do conteúdo: os avisos do parser podem ser
        // muitos, e dentro do conteúdo eles empurravam o "Importar" para fora do ecrã — o botão
        // que fecha o fluxo ficava inalcançável exactamente quando era mais preciso. Sem ficheiro
        // ainda, a barra é o pedido do ecrã: a pergunta, o botão largo e o que ele aceita.
        bottomBar = {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (temFicheiro) {
                    // O peso desigual é o que se lê no mockup: "Importar" é a acção (1.4) e
                    // "Cancelar" a saída (0.8). O texto do botão da acção não quebra nunca — com a
                    // letra do Android em "Maior", "Importar 31 dias" numa linha só precisa da
                    // largura que o peso lhe dá.
                    Row(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onVoltar,
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 48.dp)
                        ) {
                            TextoSemQuebra(
                                texto = "Cancelar",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Button(
                            enabled = podeImportar,
                            onClick = { viewModel.importar { onVoltar() } },
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                        ) {
                            TextoSemQuebra(
                                texto = textoBotaoImportar,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else {
                    // O botão fica numa linha só (é o que se toca); quem quebra, se faltar espaço, é
                    // a legenda por baixo. Com o tamanho de letra do Android em "Maior" é a legenda
                    // que muda de linha — o botão nunca transborda.
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Já guardaste o ficheiro?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = escolherFicheiro,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            TextoSemQuebra(
                                texto = "Escolher ficheiro",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Text(
                            text = "Aceita PDF e página do portal (.mht)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Tudo o que é conteúdo rola; as duas barras ficam onde estão. O `weight(1f)` dá a
            // esta coluna exactamente o espaço que sobra entre a barra de cima e a de baixo —
            // sem ele, o `verticalScroll` não tem altura máxima e não rola.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (temFicheiro) {
                    // Uma linha discreta só com o que muda: o nome do ficheiro já está no cartão da
                    // revisão, aqui só há a porta para o trocar. (No plano dos PDFs antigos o nome
                    // não aparece em lado nenhum — é o caminho de exceção e fica como estava.)
                    TextButton(
                        onClick = escolherFicheiro,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        TextoSemQuebra(
                            texto = "Trocar ficheiro",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else if (uiState.erro == null) {
                    // Sem ficheiro e sem erro: o pedido do ecrã. Com erro, o conteúdo é a mensagem e
                    // o cartão da ajuda — os três passos já lá estão, não se repetem aqui.
                    Text(
                        text = "Traz a tua escala do mês",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Faz isto uma vez por mês, em 3 passos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PassosDoFicheiro()
                }

                when {
                    uiState.aCarregar -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }

                    // A mensagem do leitor e, por baixo, os passos para quem falhou: quem escolheu a
                    // fotografia em vez da escala precisa da ajuda aqui, não num canto do ecrã.
                    uiState.erro != null -> Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.erro!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        CartaoComoObter()
                    }

                    ehPortal && uiState.revisao.isNotEmpty() -> RevisaoPortalSecao(
                        estado = uiState,
                        onAlternarDia = viewModel::alternarDia,
                        onDefinirFiltroHoje = viewModel::definirFiltroHoje,
                        onAbrirCodigo = viewModel::abrirEscolhaCodigo,
                        onFecharCodigo = viewModel::fecharEscolhaCodigo,
                        onEscolherDestino = viewModel::escolherDestino
                    )

                    // Uma página que só traz `Not available`: não há uma lista vazia sem
                    // explicação, diz-se porque é que não há nada para importar.
                    ehPortal -> Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "A página não tem dias para importar: a empresa ainda não " +
                                "publicou nenhum dia desta escala. Transfere a página outra vez " +
                                "quando a publicação estiver feita.",
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    plano != null -> PlanoPdfSecao(
                        plano = plano,
                        tiposTurno = uiState.tiposTurno,
                        avisosSubstituicao = uiState.avisosSubstituicao,
                        formatterData = formatterData,
                        nomeFicheiro = uiState.nomeFicheiro
                    )
                }
            }
        }
    }

    if (uiState.pedirConfirmacaoManual) {
        DialogoSubstituirManuais(
            dias = uiState.diasManuais,
            onSubstituir = { viewModel.importarSubstituindoManuais { onVoltar() } },
            onCancelar = viewModel::cancelarConfirmacaoManual
        )
    }
}

/**
 * O aviso dos dias que já são do utilizador.
 *
 * Um dia que ele corrigiu à mão não é substituído pela escala da empresa sem ele saber: o ecrã diz
 * quais são e volta a perguntar. Os dias que já vieram de uma importação anterior não passam por
 * aqui — esses são substituídos sem perguntar, porque é a mesma origem.
 */
@Composable
private fun DialogoSubstituirManuais(
    dias: List<LocalDate>,
    onSubstituir: () -> Unit,
    onCancelar: () -> Unit
) {
    val formatter = remember { DateTimeFormatter.ofPattern("dd/MM") }
    val lista = dias.take(8).joinToString(", ") { it.format(formatter) } +
        if (dias.size > 8) " e mais ${dias.size - 8}" else ""

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Substituir os dias que registaste?") },
        text = {
            Text(
                "${dias.size} dia(s) marcados já têm um registo teu: $lista.\n\n" +
                    "A escala da empresa passa a mandar nesses dias."
            )
        },
        confirmButton = {
            TextButton(onClick = onSubstituir) { Text("Substituir") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        }
    )
}

/**
 * O plano de um PDF antigo, como sempre foi mostrado: o ficheiro, o mês, o contrato, os dias com
 * turno e o total. Este caminho não tem revisão — o PDF é lido tal e qual —, mas mantém os avisos do
 * parser e o aviso dos dias do utilizador que vão ser preservados.
 *
 * O nome do ficheiro entra no cabeçalho como na revisão: fora dele não aparece em lado nenhum, e
 * desde que o botão do topo passou a dizer só "Trocar ficheiro" esta é a única forma de saber o que
 * está a ser importado.
 */
@Composable
private fun PlanoPdfSecao(
    plano: PlanoImportado,
    tiposTurno: List<TipoTurno>,
    avisosSubstituicao: List<SubstituicaoAviso>,
    formatterData: DateTimeFormatter,
    nomeFicheiro: String?
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Cabeçalho do Plano
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val mesAnoStr = if (plano.mesReferencia != null) {
                    val m = plano.mesReferencia.month
                        .getDisplayName(TextStyle.FULL, Locale("pt", "PT"))
                        .replaceFirstChar {
                            if (it.isLowerCase()) it.titlecase(Locale("pt", "PT"))
                            else it.toString()
                        }
                    "$m ${plano.mesReferencia.year}"
                } else "Mês não detetado"

                val contratoStr = if (plano.contratoTrabalhoMin != null) {
                    "Contrato: ${plano.contratoTrabalhoMin / 60}h"
                } else "Sem contrato especificado"

                TextoSemQuebra(
                    texto = nomeFicheiro ?: "PDF",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                TextoSemQuebra(
                    texto = "$mesAnoStr · $contratoStr",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "${plano.dias.size} dias com turno detetados",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Avisos do Parser
        if (plano.avisos.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    plano.avisos.forEach { aviso ->
                        Text(
                            text = "• $aviso",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Avisos de Substituição de Registos Manuais
        if (avisosSubstituicao.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    avisosSubstituicao.forEach { sub ->
                        Text(
                            text = "• ${sub.mensagem}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        // Lista de Dias — `Column` e não `LazyColumn`: isto já vive dentro do scroll do ecrã, e um
        // componente com scroll próprio não pode ser medido dentro de outro (ficaria com altura
        // infinita). Um mês são ~31 cartões: compor todos de uma vez é barato.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            plano.dias.forEach { dia ->
                val localDate = LocalDate.ofEpochDay(dia.epochDay)
                val diaSemana = localDate.dayOfWeek
                    .getDisplayName(TextStyle.SHORT, Locale("pt", "PT"))
                    .uppercase()

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = localDate.format(formatterData),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = diaSemana,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            // O posto do plano quando ele o diz (`CC ES`); senão o nome do turno do
                            // utilizador com estas horas exatas; e, sem um nem outro, o genérico
                            // "Turno". O plano não manda inventar um posto — manda dizer o que se
                            // sabe.
                            val postoDoDia = dia.posto
                                ?: tipoComEstasHoras(dia.inicioMin, dia.fimMin, tiposTurno)?.nome
                                ?: "Turno"
                            if (postoDoDia.isNotBlank()) {
                                Text(
                                    text = "·  $postoDoDia",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }

                        TextoSemQuebra(
                            texto = "${formatarHoraMin(dia.inicioMin)}–" +
                                formatarHoraMin(dia.fimMin),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.widthIn(min = 100.dp)
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier.widthIn(min = 56.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            TextoSemQuebra(
                                texto = formatarHoraMin(dia.duracaoMin),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Rodapé com Total
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .padding(12.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total do Horário",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatarHoraMin(plano.totalMinutos),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}


