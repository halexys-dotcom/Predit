package pt.haconnect.predit.ui.horario

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.AusenciaRepository
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.data.repository.DiaRealRepository
import pt.haconnect.predit.data.repository.MapeamentoRubricaRepository
import pt.haconnect.predit.data.repository.MunicipioRepository
import pt.haconnect.predit.data.repository.ParametrosCCTRepository
import pt.haconnect.predit.data.repository.RotacaoRepository
import pt.haconnect.predit.data.repository.RubricaRepository
import pt.haconnect.predit.data.repository.TabelaIRSRepository
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.NaturezaRubrica
import pt.haconnect.predit.domain.calc.ResultadoIRS
import pt.haconnect.predit.domain.model.milParaEuros
import pt.haconnect.predit.ui.turnos.TextoSemQuebra
import java.time.LocalDate
import java.time.format.DateTimeFormatter

import kotlin.math.abs

/** Código da rubrica de IRS: é a única linha com escalão e taxa a mostrar (v2.2.0). */
private const val CODIGO_IRS = "D02"

/**
 * Fase 8.2b.2b — conferência do recibo introduzido: por rubrica, o estimado ao lado do
 * real, com a divergência marcada quando passa 1 cêntimo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConferenciaReciboScreen(
    modifier: Modifier = Modifier,
    onVoltar: () -> Unit = {}
) {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val viewModel: ReciboViewModel = viewModel(
        factory = ReciboViewModel.Factory(
            reciboRepository = context.reciboRepository,
            contratoRepository = remember { ContratoRepository(db.contratoDao()) },
            parametrosCCTRepository = remember { ParametrosCCTRepository(db.parametrosCCTDao()) },
            rubricaRepository = remember { RubricaRepository(db.rubricaDao()) },
            diaRealRepository = remember { DiaRealRepository(db.diaRealDao()) },
            rotacaoRepository = remember { RotacaoRepository(db.rotacaoDao()) },
            tipoTurnoRepository = remember { TipoTurnoRepository(db.tipoTurnoDao()) },
            tabelaIRSRepository = remember { TabelaIRSRepository(db.tabelaIRSDao()) },
            ausenciaRepository = remember { AusenciaRepository(db.ausenciaDao()) },
            municipioRepository = remember { MunicipioRepository(db.municipioDao()) },
            mapeamentoRepository = remember {
                MapeamentoRubricaRepository(db)
            }
        )
    )

    val uiState by viewModel.uiState.collectAsState()
    var pedirConfirmacao by remember { mutableStateOf(false) }
    var menuAberto by remember { mutableStateOf(false) }

    // Fase 27d: o mesmo ActivityResultContracts.OpenDocument do ImportacaoScreen, agora com
    // filtro de MIME só para este botão (o launcher do planeamento fica como está).
    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importarRecibo(uri, context)
        }
    }
    val formatoDataFecho = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }

    // As rubricas que o utilizador mandou aparecer nesta visita (as que estão a 0,00 €). Vive em
    // rememberSaveable — sobrevive à rotação — mas não toca na BD: ao mudar de mês volta ao que o
    // recibo diz, porque o "está a zero" era do mês anterior.
    var adicionadas by rememberSaveable(saver = SaverAdicionadas) {
        mutableStateOf(emptyList<String>())
    }
    var detalhesAbertos by rememberSaveable { mutableStateOf(false) }
    var sheetAdicionarAberto by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.anoMes) { adicionadas = emptyList() }

    // v2.6 (fase 3): o catálogo do mês passa por dois filtros independentes. O primeiro é o de
    // sempre (linhasVisiveis: o que faz sentido neste mês) e não se toca; o segundo é só de desenho
    // — esconde as rubricas a 0,00 € nas duas colunas para o líquido caber no ecrã sem deslizar.
    // 3.0.1-C: o mês sem tabela salarial usa a **mesma** separação dos outros. Antes o catálogo
    // aparecia inteiro a 0,00 (com as ACR_NOT_* esbatidas); agora abre só com a nota, o cartão e o
    // "+ Adicionar rubrica · N escondidas a 0,00 €", e cada linha aparece quando o recibo lhe der
    // valor — importado do PDF ou escrito à mão depois de a pedir.
    val separadas = separarRubricas(
        linhas = linhasVisiveis(
            uiState.linhas,
            uiState.temFeriado,
            uiState.mostrarSubsidioNatal,
            uiState.mostrarSubsidioFerias,
            uiState.mostrarSubsidioFuncao,
            uiState.mostrarSindicato
        ),
        adicionadas = adicionadas.toSet()
    )
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                // v2.6 (fase 3): a barra tem quatro coisas — Voltar, o título, o "Guardar" (agora uma
                // pílula cheia, ~98 dp com os 18 dp de padding de cada lado) e o ⋮ — e daí vêm ~160
                // dp para o título (num ecrã de 360 dp com font_scale 1.3), onde "Recibo" aos 16 sp
                // do costume ocupa ~69 dp. Sobra folga; se um dia o "Guardar" voltar a comer a barra,
                // o passo é descê-lo para uma barra fixa em baixo, não encolher o título.
                title = {
                    // Fase 18d: 16 sp sem bold, com o mesmo TextoSemQuebra da barra do Contrato —
                    // todas as barras da app ficam com o mesmo tamanho visual. As guardas (1 linha,
                    // sem quebra a meio da palavra e reticências) vêm de dentro do TextoSemQuebra.
                    TextoSemQuebra(
                        texto = "Recibo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar"
                        )
                    }
                },
                actions = {
                    // v2.6 (fase 3): o "Guardar" volta a ser texto — deixou de ser o ícone Check —
                    // e as outras três ações passam para o ⋮. O contentDescription é o do ícone
                    // antigo: é o nome do botão para o leitor de ecrã e para os testes.
                    //
                    // Acerto visual: botão cheio em pílula (Button + CircleShape), com as cores
                    // primary do tema. Desativado fica esbatido mas continua a ler-se como botão —
                    // o TextButton anterior desaparecia para dentro da barra. Os 40 dp de altura
                    // mínima são a altura do M3 para botões; o toque continua nos 48 dp do
                    // minimumInteractiveComponentSize que o Button já traz.
                    Button(
                        onClick = { viewModel.guardar() },
                        enabled = uiState.podeGuardar,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .semantics { contentDescription = "Guardar recibo" }
                            .testTag("botao-guardar")
                    ) {
                        Text(
                            text = "Guardar",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp)
                        )
                    }
                    Box {
                        IconButton(onClick = { menuAberto = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                        }
                        DropdownMenu(
                            expanded = menuAberto,
                            onDismissRequest = { menuAberto = false }
                        ) {
                            // Fase 18b: item de menu a 14 sp. O "Importar" e o "Ir para hoje"
                            // viviam em ícones na barra; aqui ficam escritos por extenso.
                            val estiloItem = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
                            DropdownMenuItem(
                                text = {
                                    Text("Importar recibo (PDF)", style = estiloItem)
                                },
                                onClick = {
                                    menuAberto = false
                                    pdfLauncher.launch(arrayOf("application/pdf"))
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text("Ir para o mês atual", style = estiloItem)
                                },
                                onClick = {
                                    menuAberto = false
                                    viewModel.irParaHoje()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Apagar registo",
                                        style = estiloItem,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                enabled = uiState.podeApagar,
                                onClick = {
                                    menuAberto = false
                                    pedirConfirmacao = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.moverMes(-1) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Mês anterior do recibo"
                    )
                }
                Text(
                    text = uiState.anoMesFormatado,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    // Fase 18c: 16 sp = tamanho do título de cartão do Menu Mais (titleMedium).
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { viewModel.moverMes(1) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Mês seguinte do recibo"
                    )
                }
            }

            // v2.6 (fase 3): o cabeçalho do recibo (data de fecho, IRS retido e nota) saiu daqui e
            // passou para o "Detalhes do mês", recolhido por omissão e dentro do scroll. Fixas ficam
            // só a barra do topo e esta linha do mês.
            if (uiState.carregando) {
                Text(
                    text = "A carregar catálogo e parâmetros...",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(12.dp)
                )
            } else if (uiState.precisaContrato) {
                // 3.0.1-B: sem contrato não há categoria nem tabela salarial para estimar. Antes
                // caía no mesmo ramo do "a carregar" e ficava a rodar para sempre; o caminho para
                // sair disto é o Contrato, e é isso que o ecrã diz. (`Navegacao` bloqueia o primeiro
                // arranque quando falta a data de admissão — é outra coisa: aqui falta o contrato.)
                Text(
                    text = "Preenche primeiro o Contrato (Mais › Contrato) para conferir o recibo.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .padding(12.dp)
                        .testTag("aviso-sem-contrato")
                )
            } else {
                // Column com scroll em vez de LazyColumn: são ~20 rubricas, não vale a pena
                // virtualizar — e uma lista lazy dentro de uma Column condicional não estava a
                // desenhar os itens quando o ecrã era composto por um clique no separador.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp)
                        .testTag("lista-recibo"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // As mensagens desceram para dentro do scroll (fase 3): continuam a ser a primeira
                    // coisa a ler, mas deixam de empurrar os totais para fora num ecrã pequeno.
                    uiState.mensagemErro?.let { erro ->
                        Text(
                            text = erro,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // 3.0.1-B: mês sem tabela salarial do CCT (qualquer mês de 2024 — as tabelas
                    // semeadas começam a 01/01/2025). O estimado fica a 0,00 em tudo e só se
                    // confere o real; sem estimado não há ⚠ de divergência para mostrar.
                    uiState.avisoSemTabelaSalarial?.let { aviso ->
                        Text(
                            text = aviso,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.testTag("aviso-sem-tabela-salarial")
                        )
                    }

                    // A1: o IRS foi estimado com as tabelas de outro ano (ainda não há as deste).
                    uiState.avisoTabelasIRS?.let { aviso ->
                        Text(
                            text = aviso,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.testTag("aviso-tabelas-irs")
                        )
                    }

                    // Fase 27d: o aviso da importação fica no mesmo sítio do erro, mas em cor neutra —
                    // é informação, não falha.
                    uiState.mensagemImportacao?.let { aviso ->
                        Text(
                            text = aviso,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("aviso-importacao")
                        )
                    }

                    // 3.0.1-C: os avisos do parser continuam no estado ([ReciboUiState.avisosImportacao],
                    // para os testes de `mensagensQueAindaValem`), mas não se desenham — o ecrã mostra
                    // só a `mensagemImportacao`, como antes da ronda. Desenhá-los foi revertido a pedido.

                    // v2.6 (fase 3, ronda 3): o cartão abre em "— / por conferir" enquanto o mês não
                    // estiver gravado e o utilizador não tiver escrito (ou importado) nenhum real. Num
                    // mês sem recibo o real de cada linha nasce igual ao estimado, e o cartão lia esse
                    // preenchimento por omissão como conferência feita: Dezembro de 2026 mostrava o
                    // líquido real igual ao estimado. A decisão está em [mostrarLiquidoReal], com teste.
                    val mostraLiquidoReal = mostrarLiquidoReal(
                        linhas = uiState.linhas,
                        guardado = uiState.guardado,
                        realIntroduzido = uiState.realIntroduzido
                    )
                    CartaoTotais(uiState = uiState, temReal = mostraLiquidoReal)

                    // A linha "Sem recibo introduzido" saiu de baixo do cartão quando ele está em
                    // "por conferir": dizia o mesmo duas vezes. Fica para quando já há reais à vista
                    // (escritos ou importados) e o mês ainda não foi gravado — aí o aviso é novo.
                    if (mostraLiquidoReal && !uiState.guardado) {
                        Text(
                            text = "Sem recibo introduzido",
                            // Fase 18b: nota de estado a 12 sp.
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }

                    // 2026-10-21: as rubricas de recurso ("Outros" e "Outros" dos descontos) ficam fora
                    // da lista enquanto estiverem a zero nas duas colunas, as de feriado só aparecem
                    // nos meses com feriado, os subsídios e o sindicato só quando o mês e o contrato o
                    // justificam, e as ausências só com valor — ver linhasVisiveis. Fase 3: por cima
                    // disso, as que estão a 0,00 € nas duas colunas saem da lista e passam a poder ser
                    // pedidas no "+ Adicionar rubrica" — ver separarRubricas.
                    for (natureza in listOf(
                        NaturezaRubrica.ABONO,
                        NaturezaRubrica.DESCONTO,
                        NaturezaRubrica.INFORMATIVA
                    )) {
                        val doGrupo = separadas.comValor.filter { it.natureza == natureza }
                        if (doGrupo.isEmpty()) continue
                        Text(
                            text = when (natureza) {
                                NaturezaRubrica.ABONO -> "ABONOS"
                                NaturezaRubrica.DESCONTO -> "DESCONTOS"
                                // As ausências são informativas: não entram nos totais nem cortam
                                // o VENC, por isso têm um grupo próprio.
                                NaturezaRubrica.INFORMATIVA -> "INFORMATIVO"
                            },
                            // Fase 18c: 12 sp (igual ao subtítulo do cartão do Mais) + letterSpacing.
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                        )
                        for (linha in doGrupo) {
                            // Linha + separador num só item da lista: com o `spacedBy(6.dp)` de
                            // fora, um separador solto levava 6 dp de cada lado e engordava cada
                            // rubrica em 6 dp que não se vê.
                            Column {
                                LinhaRubrica(
                                    linha = linha,
                                    onTextoAlterado = { texto ->
                                        viewModel.atualizarValorReal(linha.rubricaId, texto)
                                    },
                                    // v2.2.1: a taxa efetiva só entra no título da linha do IRS.
                                    detalheIrs = if (linha.codigo == CODIGO_IRS) uiState.detalheIrs else null,
                                    // 3.0.1-B: sem tabela salarial o estimado é 0,00 por definição,
                                    // portanto o ⚠ de divergência (real − estimado) assinalava tudo.
                                    avisarDivergencia = !uiState.semTabelaSalarial
                                )
                                HorizontalDivider()
                            }
                        }
                    }

                    // As escondidas só se pedem se existirem: num mês em que todas as linhas do
                    // catálogo têm valor (recibo completo), o botão não aparece.
                    if (separadas.escondidas.isNotEmpty()) {
                        BotaoAdicionarRubricas(
                            quantidade = separadas.escondidas.size,
                            onClick = { sheetAdicionarAberto = true }
                        )
                    }

                    DetalhesDoMes(
                        aberto = detalhesAbertos,
                        onAlternar = { detalhesAbertos = !detalhesAbertos },
                        dataFechoTexto = uiState.dataFechoTexto,
                        onDataFecho = viewModel::atualizarDataFecho,
                        irsRetidoTexto = uiState.irsRetidoAnoTexto,
                        onIrsRetido = viewModel::atualizarIrsRetidoAno,
                        nota = uiState.nota,
                        onNota = viewModel::atualizarNota
                    )

                    TotaisRecibo(uiState)
                }
            }
    }
    }

    // Fase 3: a lista das que estão a 0,00 €. Ao escolher uma, ela entra na lista do ecrã (só em
    // memória) e o utilizador escreve o valor no campo do real, como em qualquer outra linha.
    if (sheetAdicionarAberto) {
        SheetAdicionarRubricas(
            escondidas = separadas.escondidas,
            onEscolher = { codigo ->
                adicionadas = adicionadas + codigo
                sheetAdicionarAberto = false
            },
            onFechar = { sheetAdicionarAberto = false }
        )
    }

    if (pedirConfirmacao) {
        AlertDialog(
            onDismissRequest = { pedirConfirmacao = false },
            title = { Text("Apagar o recibo") },
            text = {
                Text("Apagar o recibo de ${uiState.anoMesFormatado}? Os valores introduzidos perdem-se.")
            },
            confirmButton = {
                TextButton(onClick = {
                    pedirConfirmacao = false
                    viewModel.apagar()
                }) { Text("Apagar") }
            },
            dismissButton = {
                TextButton(onClick = { pedirConfirmacao = false }) { Text("Cancelar") }
            }
        )
    }

    // Fase 27d: o PDF trazia mais do que um recibo. Desde a 3.0.1 as folhas do mesmo mês da mesma
    // empresa já vêm fundidas num só recibo (ver fundirRecibos), portanto este seletor só aparece
    // quando sobram recibos de meses ou de empresas diferentes — aí a escolha é mesmo do
    // utilizador. Sem códigos nem valores: só o mês de referência e a data de fecho, quando o
    // recibo a traz.
    if (uiState.seletorDeReciboAberto) {
        AlertDialog(
            onDismissRequest = { viewModel.cancelarSeletor() },
            title = { Text("Encontrei vários recibos no PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Escolhe qual queres aplicar:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    uiState.recibosParaEscolher.forEach { info ->
                        val etiqueta = info.dataFecho?.let { dia ->
                            "${info.anoMesFormatado} — fecho " +
                                LocalDate.ofEpochDay(dia).format(formatoDataFecho)
                        } ?: info.anoMesFormatado
                        TextButton(
                            onClick = { viewModel.escolherRecibo(info.indice) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(etiqueta)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.cancelarSeletor() }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // A3: o recibo não traz mês legível, por isso não se sabe se é do mês visível. Só se aplica
    // com a confirmação do utilizador.
    if (uiState.confirmarReciboSemMes) {
        AlertDialog(
            onDismissRequest = { viewModel.cancelarReciboSemMes() },
            title = { Text("Recibo sem mês reconhecível") },
            text = {
                Text(
                    "Não consegui ler o mês deste recibo. Aplicar os valores a " +
                        "${uiState.anoMesFormatado}?"
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmarReciboSemMes() }) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelarReciboSemMes() }) { Text("Cancelar") }
            }
        )
    }

    // Fase 28c: o recibo trazia códigos que nenhum mapa conhece. Enquanto o utilizador não
    // disser o que são, o recibo não é aplicado — só sai daqui com "Confirmar" ou "Cancelar".
    uiState.mapeamentoPendente?.let { pendente ->
        MapeamentoModal(
            pendente = pendente,
            // A lista mostra nomes; o código só serve para gravar. A ordem é a do catálogo.
            // 2026-10-21: as duas rubricas de recurso chamam-se "Outros". Aqui o nome é uma escolha
            // do utilizador, por isso o "(desconto)" volta na de descontos — escolher a de abonos
            // somava ao líquido um valor que devia sair.
            // 3.0.1-B: as opções vêm do **catálogo** e não de uiState.linhas. Num mês sem tabela
            // salarial (ou sem contrato, ou ainda a carregar) `linhas` está vazia e o menu não
            // abria — o recibo ficava pendente sem forma de o resolver. O catálogo não depende do mês.
            rubricas = uiState.rubricasDoCatalogo
                .sortedBy { it.ordem }
                .map { rubrica ->
                    val nome = if (rubrica.codigo == RUBRICA_OUTROS_DESC) "Outros (desconto)" else rubrica.nome
                    nome to rubrica.codigo
                }
                .distinctBy { it.second },
            onEscolha = viewModel::atualizarEscolhaMapeamento,
            onConfirmar = viewModel::confirmarMapeamento,
            onCancelar = viewModel::cancelarMapeamento
        )
    }
}

/**
 * O `rememberSaveable` das rubricas pedidas nesta visita: uma lista de códigos.
 *
 * O saver é explícito para não depender do que o `Bundle` aceita guardar de uma lista devolvida
 * pelo `+` (o `emptyList()` e o `ArrayList` são `Serializable`, mas isto não é sítio para apostas).
 */
private val SaverAdicionadas = listSaver<MutableState<List<String>>, String>(
    save = { estado -> estado.value },
    restore = { codigos -> mutableStateOf(codigos) }
)

/**
 * v2.6 (fase 3): os dois líquidos, no topo da lista.
 *
 * São os totais que o ecrã já calcula ([ReciboUiState.liquidoEstimado] e
 * [ReciboUiState.liquidoReal]) — aqui não se recalcula nada. O real fica "—" e "por conferir" num mês
 * ainda por conferir: 0,00 € antes da primeira conferência lê-se como um líquido real de zero, e não
 * é isso que o recibo diz. Quem decide é [mostrarLiquidoReal] (ronda 3) — o cartão recebe a resposta
 * em `temReal`, e não a deduz das linhas, porque num mês sem recibo o real de cada linha já vem
 * preenchido com o estimado.
 *
 * Acerto visual: lado a lado, cada um com o rótulo pequeno em cima e o valor grande por baixo. O
 * FlowRow (dois por linha, no máximo) é a rede de segurança da letra "Maior": quando o valor real já
 * não cabe ao lado do estimado, passa para a linha de baixo em vez de ser cortado. Sem altura fixa —
 * o cartão cresce o que tiver de crescer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CartaoTotais(uiState: ReciboUiState, temReal: Boolean) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .testTag("cartao-totais")
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            // O SpaceBetween empurra o bloco do real contra a direita; o mínimo de 16 dp entre os
            // dois vive dentro do bloco do real (`padding start`), porque o SpaceBetween sozinho não
            // tem espaçamento mínimo: quando os dois blocos enchessem a linha, encostavam um ao
            // outro. Com os 16 dp a fazer parte da largura do real, o que acontece nesse limite é
            // ele descer de linha — nunca colar.
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 2
        ) {
            ColunaLiquido(
                rotulo = "Líquido estimado",
                valor = uiState.liquidoEstimado.milParaEuros(),
                alinhamento = Alignment.Start
            )
            ColunaLiquido(
                rotulo = "Líquido real",
                // null = ainda não há nenhum valor real escrito neste mês.
                valor = if (temReal) uiState.liquidoReal.milParaEuros() else null,
                // Encostado à direita: o rótulo e o valor alinham pelo fim do bloco.
                alinhamento = Alignment.End,
                modifier = Modifier.padding(start = 16.dp)
            )
        }
    }
}

/**
 * Um dos dois blocos do cartão de totais: rótulo pequeno em cima e valor grande por baixo.
 *
 * A largura mínima de 132 dp é o que faz o FlowRow decidir: com letra normal os dois valores cabem
 * na mesma linha, com letra "Maior" o real desce. O valor nunca quebra a meio nem passa a duas
 * linhas (um número partido não se lê): `maxLines = 1` com `softWrap = false`.
 */
@Composable
private fun ColunaLiquido(
    rotulo: String,
    valor: String?,
    alinhamento: Alignment.Horizontal,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.widthIn(min = 132.dp),
        horizontalAlignment = alinhamento
    ) {
        Text(
            text = rotulo,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (valor != null) {
            Text(
                text = valor,
                // Acerto visual (ronda 2): 20 sp (era 26). Os dois valores a 26 sp ficavam colados
                // um ao outro num ecrã estreito.
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "—",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = corPorConferir(),
                    maxLines = 1
                )
                Text(
                    text = "por conferir",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = corPorConferir(),
                    modifier = Modifier.padding(start = 6.dp, bottom = 3.dp)
                )
            }
        }
    }
}

/**
 * O âmbar do "por conferir".
 *
 * O tema é de cores dinâmicas (ver PreditTheme) e não tem uma ranhura de aviso: o `tertiary` vira
 * rosa ou verde conforme o papel de parede. Este par de âmbares é o único sítio da app onde a cor
 * não vem do esquema — é um estado ("ainda não conferido"), não parte da paleta — e tem duas
 * variantes para se ler sobre o fundo claro e sobre o escuro.
 */
@Composable
private fun corPorConferir(): Color =
    if (isSystemInDarkTheme()) Color(0xFFFFB74D) else Color(0xFF9A6400)

/**
 * O "+ Adicionar rubrica · N escondidas a 0,00 €".
 *
 * Só existe quando há linhas escondidas (ver [separarRubricas]): num mês em que todas têm valor o
 * botão não aparece.
 *
 * Acerto visual: caixa com contorno tracejado (não é um botão cheio — é uma porta para as rubricas
 * que ficaram de fora, não uma ação principal). O tracejado é desenhado à mão porque o Material não
 * tem borda pontilhada: `drawRoundRect` com `Stroke` + `dashPathEffect`. Ronda 2: os cantos são de
 * 16 dp (eram uma cápsula) — a caixa é alta, não é um botão de uma linha, e o raio fixo lê-se melhor
 * do que meia altura. O `clip(RoundedCornerShape(16.dp))` vem depois do desenho (o traço não é
 * cortado) e antes do `clickable` (o ripple fica dentro da caixa).
 */
@Composable
private fun BotaoAdicionarRubricas(quantidade: Int, onClick: () -> Unit) {
    val cor = MaterialTheme.colorScheme.primary
    val densidade = LocalDensity.current
    // Traço, espaço e raio medidos em dp: com letra grande a caixa cresce, o tracejado e o canto não.
    val dash = remember(densidade) {
        PathEffect.dashPathEffect(
            floatArrayOf(with(densidade) { 7.dp.toPx() }, with(densidade) { 5.dp.toPx() })
        )
    }
    val espessura = with(densidade) { 1.5.dp.toPx() }
    val raio = remember(densidade) { with(densidade) { 16.dp.toPx() } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .drawBehind {
                drawRoundRect(
                    color = cor,
                    cornerRadius = CornerRadius(raio, raio),
                    style = Stroke(width = espessura, pathEffect = dash)
                )
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("botao-adicionar-rubrica"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (quantidade == 1) {
                "+ Adicionar rubrica · 1 escondida a 0,00 €"
            } else {
                "+ Adicionar rubrica · $quantidade escondidas a 0,00 €"
            },
            // Ronda 2: bodyMedium (14 sp) em vez dos 13 sp do labelLarge — o texto deixou de competir
            // com o das rubricas, fica no tamanho do corpo da app.
            style = MaterialTheme.typography.bodyMedium,
            color = cor,
            textAlign = TextAlign.Center,
            softWrap = true
        )
    }
}

/**
 * v2.6 (fase 3): o cabeçalho do recibo — data de fecho, IRS retido no ano e nota — recolhido.
 *
 * Estava sempre aberto e ocupava o ecrã antes da primeira rubrica: com a nota em três linhas e a
 * letra do sistema no máximo, a lista ficava com uma faixa de dois dedos. Fechado por omissão e
 * dentro do scroll, os campos são os mesmos três, com as mesmas testTags e o mesmo comportamento
 * (é o cabeçalho que acende o "Guardar" quando muda).
 */
@Composable
private fun DetalhesDoMes(
    aberto: Boolean,
    onAlternar: () -> Unit,
    dataFechoTexto: String,
    onDataFecho: (String) -> Unit,
    irsRetidoTexto: String,
    onIrsRetido: (String) -> Unit,
    nota: String,
    onNota: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(onClick = onAlternar)
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("botao-detalhes-mes"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Acerto visual: por baixo do título, uma legenda diz o que está lá dentro. Recolhido,
            // "Detalhes do mês" sozinho não dizia se valia a pena abrir.
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Detalhes do mês",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "fecho, IRS retido, nota",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Icon(
                imageVector = if (aberto) {
                    Icons.Default.KeyboardArrowUp
                } else {
                    Icons.Default.KeyboardArrowDown
                },
                contentDescription = if (aberto) {
                    "Recolher detalhes do mês"
                } else {
                    "Abrir detalhes do mês"
                }
            )
        }

        if (aberto) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = dataFechoTexto,
                    onValueChange = onDataFecho,
                    label = { Text("Data de fecho (dd/mm/aaaa)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cabecalho-data")
                )
                OutlinedTextField(
                    value = irsRetidoTexto,
                    onValueChange = onIrsRetido,
                    label = { Text("IRS retido no ano") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cabecalho-irs")
                )
                OutlinedTextField(
                    value = nota,
                    onValueChange = onNota,
                    label = { Text("Nota (opcional)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cabecalho-nota")
                )
            }
        }
    }
}

/**
 * v2.6 (fase 3): a lista das rubricas escondidas a 0,00 €, em bottom sheet.
 *
 * Só mostra o que [separarRubricas] escondeu. As rubricas que [linhasVisiveis] já tira do mês (o
 * "Outros" a zero, o complemento de baixa, as ausências, os feriados de outro mês...) não entram
 * aqui: continuam fora do ecrã como estavam, sem lista para as pedir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetAdicionarRubricas(
    escondidas: List<LinhaConferencia>,
    onEscolher: (String) -> Unit,
    onFechar: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onFechar,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .padding(bottom = 32.dp) // espaço extra no fundo, como no modal do mapeamento
                .testTag("sheet-adicionar-rubrica"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Rubricas a 0,00 €",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Escolhe a que queres conferir: fica na lista enquanto este ecrã estiver " +
                    "aberto. Não se grava nada de novo no recibo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Lista scrollável se o catálogo do mês tiver muitas linhas a zero.
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (linha in escondidas) {
                    TextButton(
                        onClick = { onEscolher(linha.codigo) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("adicionar-${linha.codigo}")
                    ) {
                        Text(
                            text = linha.nome,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start
                        )
                    }
                }
            }
        }
    }
}

/** Uma rubrica: nome, estimado, campo do real e a divergência quando passa 1 cêntimo. */
// O `OutlinedTextFieldDefaults.DecorationBox` (ronda 2, ver o campo do real) ainda é API
// experimental do Material 3 — é o único sítio do ecrã que precisa do opt-in.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LinhaRubrica(
    linha: LinhaConferencia,
    onTextoAlterado: (String) -> Unit,
    detalheIrs: ResultadoIRS? = null,
    /**
     * 3.0.1-B: num mês sem tabela salarial o estimado é 0,00 em todas as rubricas — o ⚠ de
     * divergência (real − estimado) assinalava então qualquer valor, como se estivesse tudo errado.
     * Sem estimativa não há divergência a assinalar (ver [ReciboUiState.semTabelaSalarial]).
     */
    avisarDivergencia: Boolean = true
) {

    // O campo guarda o `TextFieldValue`, e não só o texto: ligado a uma String que volta do
    // ViewModel, cada tecla regressava com a seleção a zero e o cursor saltava para a esquerda
    // (o clássico "escreve ao contrário" dos campos controlados por texto puro). O estado é do
    // campo — chaveado pela rubrica, para não vazar de uma linha para outra — e só se reescreve
    // quando o texto muda por fora: importação do recibo, limpeza ou mudança de mês.
    var textFieldValue by remember(linha.rubricaId) {
        mutableStateOf(
            TextFieldValue(
                linha.textoRealEditavel,
                selection = TextRange(linha.textoRealEditavel.length)
            )
        )
    }
    LaunchedEffect(linha.textoRealEditavel) {
        if (textFieldValue.text != linha.textoRealEditavel) {
            textFieldValue = textFieldValue.copy(
                text = linha.textoRealEditavel,
                selection = TextRange(linha.textoRealEditavel.length)
            )
        }
    }
    val titulo = tituloRubricaIrs(linha.nome, detalheIrs)

    // Acerto visual (v2.6, fase 3): uma só Row — tudo o que é texto à esquerda, o campo do real à
    // direita. Antes, nome + estimado + campo + avisos empilhavam-se em quatro alturas e cabiam
    // cinco rubricas por ecrã; agora o aviso ⚠ e o "não conferida" descem para a coluna do texto,
    // em letra pequena, e o campo perde a etiqueta flutuante "Real".
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (linha.ativaConferencia) 1f else 0.5f)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Tudo o que é texto vive nesta coluna. O `weight(1f)` garante que é ela que cede espaço
        // quando o nome é comprido; o campo fica com a largura fixa de 120 dp.
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                // Fase 18c: só o nome da rubrica (sem o código): o VENC/HNOT/D01... já não aparece.
                // v2.2.1: no IRS a taxa efetiva do mês entra no próprio título — "IRS (4,31%)", como a
                // "Segurança Social (11%)" do catálogo — em vez de uma segunda linha "Escalão 5 · Taxa…".
                text = titulo,
                // Sem maxLines: um nome comprido passa a duas linhas em vez de ser cortado a meio.
                softWrap = true,
                // Fase 18c: título de rubrica a 14 sp (um degrau abaixo do título de cartão do Mais).
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                fontWeight = FontWeight.SemiBold
            )
            // "est." em vez do "Estimado:" da fase 18b: são dez caracteres a menos na linha, e o
            // que interessa é o número. Um só Text, para o testo continuar a ser "est. 1 137,98 €".
            Text(
                text = "est. ${linha.valorEstimado.milParaEuros()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // v2.2.1: da antiga linha de detalhe ficam só as notas que explicam o número (IRS Jovem,
            // redução de novembro, IRS autónomo dos subsídios, base fora da tabela). Num mês normal
            // não há nota nenhuma e a linha do IRS pesa o mesmo que as outras.
            notasIrs(detalheIrs)?.let { notas ->
                Text(
                    text = notas,
                    // Num telefone estreito a nota mais longa ("inclui IRS autónomo de subsídios")
                    // não cabe numa linha — e truncada não explicava nada: duas, com as curtas a
                    // caber numa.
                    maxLines = 2, softWrap = true, overflow = TextOverflow.Ellipsis,
                    // Fase 18b: 11 sp (labels), na cor secundária — é informação, não uma rubrica.
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("notas-irs")
                )
            }
            // Esbatida como antes (o `alpha` da Row), com o porquê em letra pequena na coluna do
            // texto em vez de uma quarta linha a toda a largura.
            if (!linha.ativaConferencia) {
                Text(
                    text = "não conferida",
                    // Fase 18b: 11 sp (labels).
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.outline
                )
            }
            if (avisarDivergencia && linha.temDivergencia) {
                val sinal = if (linha.divergencia < 0L) "\u2212" else "+"
                Text(
                    text = "\u26A0 $sinal${abs(linha.divergencia).milParaEuros()}",
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    // Fase 18b: 11 sp, na cor de erro.
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("divergencia-${linha.codigo}")
                )
            }
        }

        // Campo do real. Ronda 2:
        //  - largura fixa de 120 dp em todas as linhas e secções (`width`, não `widthIn`): com
        //    larguras diferentes de linha para linha, os números deixavam de se alinhar na coluna;
        //  - 48 dp de altura, e não os 52 de antes: o `OutlinedTextField` pronto tem 16 dp de padding
        //    interno em cima e em baixo. Aqui o `contentPadding` é 12 dp nas laterais e 8 dp em
        //    cima/baixo (36 dp de conteúdo dentro de 48), e a única forma pública de o mudar é montar
        //    o campo com o `BasicTextField` e desenhar o contorno com o `DecorationBox` do Material 3
        //    — que é o mesmo contorno (raio 4 dp, cores, foco e erro) do `OutlinedTextField`.
        //  - sem etiqueta flutuante (era ela que obrigava aos 56 dp); o "0,00" faz esse papel.
        val fonteInteracao = remember { MutableInteractionSource() }
        BasicTextField(
            value = textFieldValue,
            onValueChange = { novoValor ->
                textFieldValue = novoValor
                onTextoAlterado(novoValor.text)
            },
            modifier = Modifier
                .width(120.dp)
                .heightIn(min = 48.dp)
                // O leitor de ecrã deixa de ouvir só "campo de texto" e passa a ouvir de que rubrica é.
                .semantics { contentDescription = "Real, $titulo" }
                .testTag("campo-${linha.codigo}"),
            // Não se confere o que não se quer conferir: a flag é do catálogo.
            enabled = linha.ativaConferencia,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                textAlign = TextAlign.End,
                // Desativado perde a cor do texto como no OutlinedTextField (38% de opacidade).
                color = if (linha.ativaConferencia) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                }
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            interactionSource = fonteInteracao,
            decorationBox = { innerTextField ->
                OutlinedTextFieldDefaults.DecorationBox(
                    value = textFieldValue.text,
                    innerTextField = innerTextField,
                    enabled = linha.ativaConferencia,
                    singleLine = true,
                    visualTransformation = VisualTransformation.None,
                    interactionSource = fonteInteracao,
                    isError = linha.textoInvalido,
                    placeholder = {
                        Text(
                            text = "0,00",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        )
    }
}

/** Rodapé com os totais estimados e os reais, em quatro linhas alinhadas. */
@Composable
private fun TotaisRecibo(uiState: ReciboUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        HorizontalDivider()
        // Totais estimados
        Text(
            text = "Totais estimados",
            // Fase 18c: 14 sp (igual ao título de rubrica).
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LinhaTotal("Abonos", uiState.totalAbonosEstimado)
        LinhaTotal("Desc.", uiState.totalDescontosEstimado)
        LinhaTotal("Líquido", uiState.liquidoEstimado, destaque = true)

        Spacer(modifier = Modifier.height(12.dp))

        // Totais reais
        Text(
            text = "Totais reais",
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LinhaTotal("Abonos", uiState.totalAbonosReal)
        LinhaTotal("Desc.", uiState.totalDescontosReal)
        LinhaTotal("Líquido", uiState.liquidoReal, destaque = true)
    }
}

/** Uma linha do rodapé: rótulo à esquerda, valor à direita. */
@Composable
private fun LinhaTotal(
    rotulo: String,
    valorMil: Long,
    destaque: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = rotulo,
            // Fase 18b: rótulos e valores das linhas do rodapé a 13 sp.
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            fontWeight = if (destaque) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = valorMil.milParaEuros(),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            fontWeight = if (destaque) FontWeight.Bold else FontWeight.Medium,
            color = if (destaque) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End
        )
    }
}

/**
 * Fase 28c: o recibo trazia códigos que nenhum mapa conhece. Por cada linha, o utilizador diz
 * qual é a rubrica da app; "Confirmar" só fica ativo quando todos os códigos distintos têm
 * destino escolhido.
 *
 * A lista mostra o **nome** da rubrica, nunca o código (regra da fase 18c): o código é o que
 * fica gravado na BD, o nome é o que se lê.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapeamentoModal(
    pendente: MapeamentoPendente,
    rubricas: List<Pair<String, String>>, // Nome -> Código
    onEscolha: (String, String) -> Unit,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // O mesmo código pode vir em duas linhas do recibo (RCR + RCRA): o destino é um só.
    val itensUnicos = pendente.itens.distinctBy { it.codigoOriginal }
    val todosMapeados = itensUnicos.all { it.codigoOriginal in pendente.escolhas }

    ModalBottomSheet(
        onDismissRequest = onCancelar,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .padding(bottom = 32.dp) // espaço extra no fundo
                .testTag("modal-mapeamento"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Rubricas por mapear",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            val empresa = pendente.empresaEmissora
            if (empresa == null) {
                Text(
                    text = "Empresa não detetada — o mapeamento vale só para esta importação, " +
                        "não fica memorizado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Text(
                    text = "Recibo de $empresa",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Diz-nos o que são estas rubricas:",
                style = MaterialTheme.typography.bodyMedium
            )

            // Lista scrollável se houver muitos itens
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itensUnicos.forEach { item ->
                    ItemMapeamentoRow(
                        item = item,
                        rubricas = rubricas,
                        escolhaAtual = pendente.escolhas[item.codigoOriginal],
                        onEscolha = { codigoInterno -> onEscolha(item.codigoOriginal, codigoInterno) }
                    )
                }
            }

            // 28c: botoes empilhados e a largura toda. Lado a lado, "Cancelar importacao" e
            // "Confirmar mapeamento" nao cabiam na mesma linha em ecra pequeno (o texto era
            // cortado a meio da palavra).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onConfirmar,
                    enabled = todosMapeados,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guardar-mapeamento")
                ) {
                    Text("Confirmar mapeamento", maxLines = 1)
                }
                TextButton(
                    onClick = onCancelar,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancelar importação", maxLines = 1)
                }
            }
        }
    }
}

/**
 * Uma linha do recibo sem destino. O valor aparece em euros: é o que o utilizador reconhece no
 * papel. A sugestão da heurística ([ItemMapeamento.sugestao]) já vai pré-selecionada e conta
 * como escolha (28g): o "Confirmar" só espera pelas linhas que a heurística não soube mapear.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemMapeamentoRow(
    item: ItemMapeamento,
    rubricas: List<Pair<String, String>>,
    escolhaAtual: String?,
    onEscolha: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selecionada = rubricas.find { it.second == (escolhaAtual ?: item.sugestao) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Linha ${item.linha} — ${item.descricao} — ${item.valor.milParaEuros()}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = Modifier.padding(top = 4.dp)
        ) {
            OutlinedTextField(
                value = selecionada?.first ?: "Selecionar rubrica...",
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag("mapeamento-${item.codigoOriginal}")
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                rubricas.forEach { (nome, codigo) ->
                    DropdownMenuItem(
                        text = { Text(nome) },
                        onClick = {
                            onEscolha(codigo)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
