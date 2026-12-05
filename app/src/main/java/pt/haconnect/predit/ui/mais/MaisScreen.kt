package pt.haconnect.predit.ui.mais

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import pt.haconnect.predit.BuildConfig
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.R
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.ui.turnos.BadgeStatus
import pt.haconnect.predit.ui.turnos.TextoSemQuebra

// Maqueta 8A (painel A, «Logótipo no cabeçalho»). Os números são todos em dp de desenho; a 1,3 de
// letra só os textos crescem, e para isso há o auto-reduzir das linhas.

/** O lado do mosaico do ícone: 40 dp, igual em todas as linhas. */
private val LADO_DO_MOSAICO = 40.dp

/** O raio dos cantos do mosaico (12 dp na maqueta): quadrado de cantos redondos, não um círculo. */
private val RAIO_DO_MOSAICO = 12.dp

/** O lado do ícone lá dentro: 22 dp de traço. */
private val LADO_DO_ICONE = 22.dp

/** O raio dos cantos do cartão do grupo. */
private val RAIO_DO_CARTAO = 20.dp

/** A margem lateral dos grupos. A maqueta pede 24 dp, mas a 1,3 de letra 16 dp é o que deixa o
 *  subtítulo numa só linha. */
private val MARGEM_LATERAL = 16.dp

/** O espaço entre a barra de estado e o topo do logótipo (o inset do sistema conta uma vez só). */
private val ESPACO_ATE_AO_LOGOTIPO = 16.dp

/** O recuo horizontal do conteúdo da linha, até ao mosaico. */
private val RECUO_DA_LINHA = 12.dp

/** O padding vertical da linha (8 dp em cima e em baixo do mosaico de 40 dp, o que dá a linha de
 *  56 dp que faz as 8 entradas caberem sem deslizar a 1,3 de letra neste ecrã). */
private val RECUO_VERTICAL_DA_LINHA = 8.dp

/** O espaço entre o mosaico e o texto. */
private val ESPACO_MOSAICO_TEXTO = 14.dp

/** O espaço entre o título e o subtítulo. */
private val ESPACO_TITULO_SUBTITULO = 2.dp

/** A área de toque mínima da linha inteira. */
private val ALTURA_MINIMA_DO_TOQUE = 48.dp

/** O espaço acima da legenda do grupo (10 dp) e entre a legenda e o cartão (4 dp): a maqueta 8A pede
 *  14/6, mas a 1,3 de letra é este par de valores que deixa a oitava linha inteira acima da barra. */
private val ESPACO_ACIMA_DA_LEGENDA = 10.dp
private val ESPACO_ABAIXO_DA_LEGENDA = 4.dp

/** O corpo do título da linha e o piso a que o auto-reduzir pode descer. */
private val CORPO_DO_TITULO = 17.sp
private val PISO_DO_TITULO = 14.sp

/** O corpo do subtítulo e o piso do auto-reduzir. */
private val CORPO_DO_SUBTITULO = 13.sp
private val PISO_DO_SUBTITULO = 11.sp

/** A altura da linha do texto, em múltiplos do corpo: sem alturas fixas, cresce com a letra. */
private const val ALTURA_DA_LINHA = 1.15f

/** A legenda do grupo: 12 sp a negrito com 0,12 em de espaçamento. */
private val CORPO_DA_LEGENDA = 12.sp
private val ESPACAMENTO_DA_LEGENDA = 0.12.em

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaisScreen(
    modifier: Modifier = Modifier,
    onNavegarParaContrato: () -> Unit = {},
    onNavegarParaAusencias: () -> Unit = {},
    onNavegarParaImportarPdf: () -> Unit = {},
    onNavegarParaRecibo: () -> Unit = {},
    onNavegarParaSimuladorIrs: () -> Unit = {},
    onNavegarParaBackups: () -> Unit = {},
    onNavegarParaAtualizacoes: () -> Unit = {},
    onNavegarParaAcerca: () -> Unit = {}
) {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val contratoRepository = remember { ContratoRepository(db.contratoDao()) }
    val contrato by contratoRepository.observar().collectAsState(initial = null)

    val dataNula = contrato?.dataAdmissao == null

    // 12e A.3 - sem TopAppBar "Mais": o logotipo do Predit no topo faz de título. O cabeçalho e os
    // três grupos (trabalho, escala, app) cabem num ecrã normal; o `verticalScroll` fica para os
    // telemóveis pequenos e para o tamanho de letra "Maior".
    Scaffold(
        modifier = modifier,
        // O Scaffold de fora (o da barra inferior, em Navegacao) já desconta a barra de estado e a
        // barra de navegação. Repetir o inset aqui era o que punha ~54 dp entre a barra de estado e
        // o logótipo (o mesmo defeito que a Escala teve): aqui conta zero, e os 16 dp até ao
        // logótipo vêm do padding da coluna.
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = MARGEM_LATERAL,
                    end = MARGEM_LATERAL,
                    top = ESPACO_ATE_AO_LOGOTIPO,
                    bottom = 16.dp
                )
        ) {
            CabecalhoPredit()

            GrupoMenu(titulo = "O MEU TRABALHO") {
                LinhaMenu(
                    titulo = "Contrato",
                    legenda = "Categoria, regime e município",
                    onClick = onNavegarParaContrato,
                    iconeRes = R.drawable.ic_menu_contrato,
                    selo = if (dataNula) {
                        {
                            BadgeStatus(
                                texto = "Preencher data",
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    } else {
                        null
                    }
                )

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Recibo de vencimento",
                    legenda = "Conferir o recibo do mês",
                    onClick = onNavegarParaRecibo,
                    testTag = "entrada-recibo",
                    iconeRes = R.drawable.ic_menu_recibo
                )

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Simulador de IRS",
                    legenda = "A pagar ou a receber",
                    onClick = onNavegarParaSimuladorIrs,
                    testTag = "entrada-simulador-irs",
                    iconeRes = R.drawable.ic_menu_simulador_irs
                )
            }

            GrupoMenu(titulo = "ESCALA") {
                LinhaMenu(
                    titulo = "Importar escala",
                    legenda = "PDF ou página do portal (.mht)",
                    // A 1,3 de letra o subtítulo completo não cabe no piso de 11 sp: a linha cai
                    // para esta versão curta, como a maqueta autoriza. As outras linhas não mudam.
                    legendaCurta = "PDF ou portal (.mht)",
                    onClick = onNavegarParaImportarPdf,
                    iconeRes = R.drawable.ic_menu_importar_escala
                )

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Ausências",
                    legenda = "Férias e baixas registadas",
                    onClick = onNavegarParaAusencias,
                    iconeRes = R.drawable.ic_menu_ausencias
                )
            }

            GrupoMenu(titulo = "APP") {
                LinhaMenu(
                    titulo = "Backups",
                    legenda = "Guardar e restaurar os teus dados",
                    onClick = onNavegarParaBackups,
                    testTag = "entrada-backups",
                    iconeRes = R.drawable.ic_menu_backups
                )

                // A entrada "Atualizacoes" so existe no flavor github. No flavor playstore,
                // a Play Store gere as atualizacoes e o ecra nao deve estar acessivel.
                if (BuildConfig.OTA_ATIVO) {
                    DivisoriaMenu()

                    LinhaMenu(
                        titulo = "Atualizações",
                        legenda = "Verificar se há versão nova",
                        onClick = onNavegarParaAtualizacoes,
                        testTag = "entrada-atualizacoes",
                        iconeRes = R.drawable.ic_atualizacao
                    )
                }

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Acerca",
                    legenda = "Ajuda e agradecimentos",
                    onClick = onNavegarParaAcerca,
                    testTag = "entrada-acerca",
                    iconeRes = R.drawable.ic_menu_acerca
                )
            }
        }
    }
}

/**
 * O cabeçalho do Menu Mais: o logotipo e a versão.
 *
 * O logotipo fica — é o que distingue o Predit de qualquer outra app de escalas — e a versão ao lado
 * poupa uma entrada na lista só para dizer o número que já se vê no Acerca.
 */
@Composable
private fun CabecalhoPredit() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colorResource(id = R.color.ic_launcher_background)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_predit_sobre),
                contentDescription = "Predit",
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Predit",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Versão ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Um grupo de entradas: a legenda do grupo e um cartão só com as linhas dele.
 *
 * Um cartão por grupo, e não um cartão por entrada: oito cartões soltos liam-se como oito coisas sem
 * relação e a lista crescia até sair do ecrã. Na maqueta 8A a legenda fica a 14 dp do grupo de cima
 * e a 6 dp do cartão, alinhada com a borda do cartão (não com o texto das linhas); aqui são 10/4 dp
 * para as oito linhas caberem a 1,3 de letra.
 */
@Composable
private fun GrupoMenu(
    titulo: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.padding(top = ESPACO_ACIMA_DA_LEGENDA),
        verticalArrangement = Arrangement.spacedBy(ESPACO_ABAIXO_DA_LEGENDA)
    ) {
        TextoSemQuebra(
            texto = titulo,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = CORPO_DA_LEGENDA,
                lineHeight = CORPO_DA_LEGENDA * 1.2f,
                letterSpacing = ESPACAMENTO_DA_LEGENDA
            ),
            textAlign = TextAlign.Start
        )

        // O cartão do grupo é o tom de container do tema (o mesmo que o `ElevatedCard` usava), sem
        // sombra: a maqueta desenha-o chapado.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(RAIO_DO_CARTAO)
        ) {
            Column(content = content)
        }
    }
}

/** A linha fina entre duas entradas do mesmo grupo, de bordo a bordo do cartão. */
@Composable
private fun DivisoriaMenu() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/**
 * O mosaico do ícone: 40 dp de quadrado com 12 dp de canto, fundo escuro e o ícone de traço em
 * `primary` (maqueta 8A). O fundo é o container mais claro do tema — mais claro que o cartão do
 * grupo, que é o que dá o relevo escuro da maqueta sem hexadecimais soltos.
 */
@Composable
private fun MosaicoDoIcone(@DrawableRes iconeRes: Int) {
    Box(
        modifier = Modifier
            .size(LADO_DO_MOSAICO)
            .clip(RoundedCornerShape(RAIO_DO_MOSAICO))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconeRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(LADO_DO_ICONE)
        )
    }
}

/**
 * Uma entrada do menu: o mosaico, o título, o subtítulo e, se houver, um selo. Sem seta — a maqueta
 * 8A não a tem —, mas a linha inteira continua a ser a área de toque, com 48 dp de altura mínima.
 *
 * Título e subtítulo ficam numa só linha: o auto-reduzir desce o título até 14 sp e o subtítulo até
 * 11 sp antes de aceitar reticências. O subtítulo do Importar escala tem uma versão curta
 * ([legendaCurta]) que só entra se a longa não couber no piso.
 */
@Composable
private fun LinhaMenu(
    titulo: String,
    legenda: String,
    onClick: () -> Unit,
    @DrawableRes iconeRes: Int,
    testTag: String? = null,
    legendaCurta: String? = null,
    selo: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .heightIn(min = ALTURA_MINIMA_DO_TOQUE)
            .padding(horizontal = RECUO_DA_LINHA, vertical = RECUO_VERTICAL_DA_LINHA),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ESPACO_MOSAICO_TEXTO)
    ) {
        MosaicoDoIcone(iconeRes)

        ColunaDeTextos(
            titulo = titulo,
            legenda = legenda,
            legendaCurta = legendaCurta,
            modifier = Modifier.weight(1f)
        )

        selo?.invoke()
    }
}

/**
 * O título e o subtítulo de uma linha, numa só linha cada.
 *
 * A largura que sobra depois do mosaico (e do selo, quando existe) e a altura do mosaico (40 dp) são
 * o orçamento desta coluna. É com elas que se mede o texto antes de o desenhar: primeiro desce o
 * título (17 → 14 sp), depois o subtítulo (13 → 11 sp), depois o respiro entre os dois (2 → 0 dp) e
 * só no fim, se a versão longa do subtítulo não couber no piso, é que entra a versão curta
 * ([legendaCurta]). Reticências são o último recurso — o `TextoSemQuebra` corta, não quebra.
 *
 * O orçamento de altura é o que mantém a linha nos 60 dp da maqueta a qualquer tamanho de letra: com
 * 17/13 sp a letra a 1,0 cabe nos 40 dp do mosaico, a 1,3 só cabe com os pisos de 14/11 sp.
 */
@Composable
private fun ColunaDeTextos(
    titulo: String,
    legenda: String,
    legendaCurta: String?,
    modifier: Modifier = Modifier
) {
    val medidor = rememberTextMeasurer()
    val densidade = LocalDensity.current
    val alturaDoMosaico = with(densidade) { LADO_DO_MOSAICO.roundToPx() }
    val estiloDoTitulo = MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = CORPO_DO_TITULO,
        lineHeight = CORPO_DO_TITULO * ALTURA_DA_LINHA,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    val estiloDoSubtitulo = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.Normal,
        fontSize = CORPO_DO_SUBTITULO,
        lineHeight = CORPO_DO_SUBTITULO * ALTURA_DA_LINHA,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    val corposDoTitulo = remember { corposAteAoPiso(CORPO_DO_TITULO, PISO_DO_TITULO) }
    val corposDoSubtitulo = remember { corposAteAoPiso(CORPO_DO_SUBTITULO, PISO_DO_SUBTITULO) }

    BoxWithConstraints(modifier = modifier) {
        val larguraDisponivel = constraints.maxWidth

        // Cabe na largura da coluna, numa linha só.
        fun cabeNoLargo(texto: String, estilo: TextStyle): Boolean = medidor.measure(
            text = texto,
            style = estilo,
            maxLines = 1,
            softWrap = false,
            constraints = Constraints()
        ).size.width <= larguraDisponivel

        fun alturaDe(texto: String, estilo: TextStyle): Int =
            medidor.measure(text = texto, style = estilo, maxLines = 1).size.height

        fun comCorpo(base: TextStyle, corpo: Float): TextStyle =
            base.copy(fontSize = corpo.sp, lineHeight = (corpo * ALTURA_DA_LINHA).sp)

        fun nosPixels(valor: Dp): Int = with(densidade) { valor.roundToPx() }

        val escolha = remember(larguraDisponivel, titulo, legenda, legendaCurta) {
            val textosDoSubtitulo = listOfNotNull(legenda, legendaCurta)
            val respiros = listOf(ESPACO_TITULO_SUBTITULO, 0.dp)
            val candidatos = buildList {
                // A ordem dos ciclos é a ordem de preferência: subtítulo longo antes do curto,
                // respiro de 2 dp antes de 0, título e subtítulo maiores antes dos pisos.
                for (textoSub in textosDoSubtitulo) {
                    for (respiro in respiros) {
                        for (corpoTitulo in corposDoTitulo) {
                            for (corpoSub in corposDoSubtitulo) {
                                val estiloT = comCorpo(estiloDoTitulo, corpoTitulo)
                                val estiloS = comCorpo(estiloDoSubtitulo, corpoSub)
                                val altura = alturaDe(titulo, estiloT) +
                                    alturaDe(textoSub, estiloS) + nosPixels(respiro)
                                if (altura <= alturaDoMosaico &&
                                    cabeNoLargo(titulo, estiloT) &&
                                    cabeNoLargo(textoSub, estiloS)
                                ) {
                                    add(EscolhaDosTextos(textoSub, estiloT, estiloS, respiro))
                                }
                            }
                        }
                    }
                }
            }
            // Se nem os pisos couberem no orçamento, fica nos pisos com o texto que houver: a linha
            // cresce uns dp (nunca corta o texto) e o ecrã desliza, que é o fallback combinado.
            candidatos.firstOrNull() ?: EscolhaDosTextos(
                subtitulo = textosDoSubtitulo.last(),
                estiloDoTitulo = comCorpo(estiloDoTitulo, PISO_DO_TITULO.value),
                estiloDoSubtitulo = comCorpo(estiloDoSubtitulo, PISO_DO_SUBTITULO.value),
                respiro = 0.dp
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(escolha.respiro)) {
            TextoSemQuebra(
                texto = titulo,
                style = escolha.estiloDoTitulo,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start
            )
            TextoSemQuebra(
                texto = escolha.subtitulo,
                style = escolha.estiloDoSubtitulo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start
            )
        }
    }
}

/** O que o auto-ajustar escolheu para uma linha. */
private data class EscolhaDosTextos(
    val subtitulo: String,
    val estiloDoTitulo: TextStyle,
    val estiloDoSubtitulo: TextStyle,
    val respiro: Dp
)

/** A escada de corpos do maior para o piso, de 1 em 1 sp, com o piso incluído no fim. */
private fun corposAteAoPiso(maior: TextUnit, piso: TextUnit): List<Float> =
    generateSequence(maior.value) { it - 1f }
        .takeWhile { it > piso.value }
        .toList() + piso.value


