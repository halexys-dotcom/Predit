package pt.haconnect.predit.ui.mais

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pt.haconnect.predit.BuildConfig
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.R
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.ui.turnos.BadgeStatus

/** O lado do quadrado do ícone de cada linha (o ícone tem 22 dp lá dentro). */
private val LADO_CAIXA_ICONE = 40.dp

/** O recuo da linha fina entre duas entradas: o texto começa onde o título começa. */
private val RECUO_DIVISORIA = 68.dp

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
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CabecalhoPredit()

            GrupoMenu(titulo = "O MEU TRABALHO") {
                LinhaMenu(
                    titulo = "Contrato",
                    legenda = "Categoria, regime e município",
                    onClick = onNavegarParaContrato,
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
                    },
                    icone = { Icon(Icons.Default.Person, contentDescription = null) }
                )

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Recibo de vencimento",
                    legenda = "Conferir o recibo do mês",
                    onClick = onNavegarParaRecibo,
                    testTag = "entrada-recibo",
                    icone = { Icon(Icons.Default.CheckCircle, contentDescription = null) }
                )

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Simulador de IRS",
                    legenda = "A pagar ou a receber",
                    onClick = onNavegarParaSimuladorIrs,
                    testTag = "entrada-simulador-irs",
                    icone = { Icon(painterResource(R.drawable.ic_calculo), contentDescription = null) }
                )
            }

            GrupoMenu(titulo = "ESCALA") {
                LinhaMenu(
                    titulo = "Importar escala",
                    legenda = "PDF ou página do portal (.mht)",
                    onClick = onNavegarParaImportarPdf,
                    icone = { Icon(Icons.Default.Add, contentDescription = null) }
                )

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Ausências",
                    legenda = "Férias e baixas registadas",
                    onClick = onNavegarParaAusencias,
                    icone = { Icon(Icons.Default.DateRange, contentDescription = null) }
                )
            }

            GrupoMenu(titulo = "APP") {
                LinhaMenu(
                    titulo = "Backups",
                    legenda = "Guardar e restaurar os teus dados",
                    onClick = onNavegarParaBackups,
                    testTag = "entrada-backups",
                    icone = { Icon(Icons.Default.Refresh, contentDescription = null) }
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
                        icone = {
                            Icon(
                                painterResource(R.drawable.ic_atualizacao),
                                contentDescription = null
                            )
                        }
                    )
                }

                DivisoriaMenu()

                LinhaMenu(
                    titulo = "Acerca",
                    legenda = "Ajuda e agradecimentos",
                    onClick = onNavegarParaAcerca,
                    testTag = "entrada-acerca",
                    icone = { Icon(Icons.Default.Info, contentDescription = null) }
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp),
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
 * Um grupo de entradas: o nome do grupo e um cartão só com as linhas dele.
 *
 * Um cartão por grupo, e não um cartão por entrada: oito cartões soltos liam-se como oito coisas sem
 * relação e a lista crescia até sair do ecrã.
 */
@Composable
private fun GrupoMenu(
    titulo: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(content = content)
        }
    }
}

/** A linha fina entre duas entradas do mesmo grupo. */
@Composable
private fun DivisoriaMenu() {
    HorizontalDivider(
        modifier = Modifier.padding(start = RECUO_DIVISORIA),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/**
 * Uma entrada do menu: o ícone num quadrado, o título, a legenda e, se houver, um selo.
 *
 * A linha inteira é a área de toque, com 48 dp de altura mínima. O título e a legenda quebram linha
 * quando o tamanho de letra do Android está em "Maior" — a única coisa que não muda de sítio é a
 * seta.
 */
@Composable
private fun LinhaMenu(
    titulo: String,
    legenda: String,
    onClick: () -> Unit,
    icone: @Composable () -> Unit,
    testTag: String? = null,
    selo: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(LADO_CAIXA_ICONE)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            // `LocalContentColor` põe o ícone da cor do fundo do quadrado, sem hexadecimais soltos
            // nem tints repetidos em cada chamada.
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                icone()
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = legenda,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        selo?.invoke()

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
