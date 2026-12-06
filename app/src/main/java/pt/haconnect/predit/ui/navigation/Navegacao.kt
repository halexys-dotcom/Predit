package pt.haconnect.predit.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.R
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.ui.contrato.ContratoScreen
import pt.haconnect.predit.ui.escala.AusenciasScreen
import pt.haconnect.predit.ui.escala.EditorAusenciaScreen
import pt.haconnect.predit.ui.escala.EscalaScreen
import pt.haconnect.predit.ui.horario.ConferenciaReciboScreen
import pt.haconnect.predit.ui.horario.EditorDiaRealScreen
import pt.haconnect.predit.ui.horario.HorarioScreen
import pt.haconnect.predit.ui.importacao.ImportacaoScreen
import pt.haconnect.predit.ui.mais.AcercaScreen
import pt.haconnect.predit.ui.mais.BackupsScreen
import pt.haconnect.predit.ui.mais.MaisScreen
import pt.haconnect.predit.ui.mais.SimuladorIrsScreen
import pt.haconnect.predit.ui.mais.VerificarAtualizacoesScreen
import pt.haconnect.predit.ui.turnos.AplicarRotacaoScreen
import pt.haconnect.predit.ui.turnos.EditorRotacaoScreen
import pt.haconnect.predit.ui.turnos.EditorTipoTurnoScreen
import pt.haconnect.predit.ui.turnos.TurnosScreen

enum class Destino(val rota: String, val titulo: String) {
    CALENDARIO("calendario", "Escala"),
    // O nome visível do 2.º separador é «Horas»; a rota, o destino e o ecrã (HorarioScreen) não
    // mudaram. O ícone de cada separador vive em [IconeDoDestino].
    HORARIO("horario", "Horas"),
    TURNOS("turnos", "Turnos"),
    MAIS("mais", "Mais")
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
private fun IconeDoDestino(destino: Destino) {
    when (destino) {
        Destino.CALENDARIO -> Icon(
            Icons.Default.DateRange,
            contentDescription = destino.titulo
        )
        Destino.HORARIO -> Icon(
            painter = painterResource(R.drawable.ic_barra_horas),
            contentDescription = destino.titulo
        )
        Destino.TURNOS -> Icon(
            Icons.Default.Refresh,
            contentDescription = destino.titulo
        )
        Destino.MAIS -> Icon(
            Icons.Default.MoreVert,
            contentDescription = destino.titulo
        )
    }
}

@Composable
fun PreditApp() {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val contratoRepository = remember { ContratoRepository(db.contratoDao()) }
    val contrato by contratoRepository.observar().collectAsState(initial = null)

    val bloquearPrimeiroArranque = contrato != null && contrato?.dataAdmissao == null && !contrato!!.primeiroArranqueConcluido

    if (bloquearPrimeiroArranque) {
        ContratoScreen(
            ehPrimeiroArranque = true,
            onVoltar = {}
        )
    } else {
        val navController = rememberNavController()
        val entradaAtual by navController.currentBackStackEntryAsState()
        val rotaAtual = entradaAtual?.destination?.route

        // A barra inferior vive neste Scaffold, não no EscalaScreen, mas quem sabe se há modo de
        // seleção é a Escala: o estado sobe por callback (fase 5, ronda 3). Com o modo ligado a
        // barra sai e o painel da seleção fica encostado ao fundo, como na maqueta. O modo só
        // existe com pelo menos um dia escolhido (ronda 4): tirar o último dia, o X do painel, o
        // voltar do sistema ou a marcação fazem a barra voltar. Ao sair do ecrã Escala ou ao
        // recriar a atividade a barra volta sempre: o EscalaScreen repõe isto a falso ao sair.
        var modoSelecaoNaEscala by rememberSaveable { mutableStateOf(false) }
        val layoutDirection = LocalLayoutDirection.current
        val rotasDaBarra = remember { Destino.entries.map { it.rota } }
        val exibeBarraInferior = barraInferiorVisivel(rotaAtual, rotasDaBarra, modoSelecaoNaEscala)

        Scaffold(
            bottomBar = {
                AnimatedVisibility(
                    visible = exibeBarraInferior,
                    // Curta: a barra sobe/desce enquanto o painel da seleção assenta no fundo. A
                    // altura acompanha (expand/shrink) para o calendário crescer ao mesmo tempo,
                    // sem um salto no fim da animação.
                    enter = fadeIn(tween(180)) +
                        expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(180)),
                    exit = fadeOut(tween(180)) +
                        shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(180))
                ) {
                    NavigationBar {
                        Destino.entries.forEach { destino ->
                            NavigationBarItem(
                                selected = rotaAtual == destino.rota,
                                onClick = {
                                    navController.navigate(destino.rota) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { IconeDoDestino(destino) },
                                label = {
                                    Text(
                                        text = destino.titulo,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            // No modo de seleção o conteúdo passa a ir até ao fundo do ecrã: o painel pinta o
            // fundo até à margem e respeita o inset do gesto por dentro. Sem isto ficava uma faixa
            // da cor do Scaffold entre o painel e o rebordo do ecrã.
            val paddingDoConteudo = if (modoSelecaoNaEscala) {
                PaddingValues(
                    start = padding.calculateStartPadding(layoutDirection),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(layoutDirection),
                    bottom = 0.dp
                )
            } else {
                padding
            }

            NavHost(
                navController = navController,
                startDestination = Destino.CALENDARIO.rota,
                modifier = Modifier.padding(paddingDoConteudo)
            ) {
                composable(Destino.CALENDARIO.rota) {
                    EscalaScreen(
                        onNavegarParaTurnos = {
                            navController.navigate(Destino.TURNOS.rota) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        // Fase 19/2.6: com o modo de escala em PDF o estado vazio da Escala abre
                        // directamente o Importar escala — o Menu Mais deixou de ser caminho
                        // obrigatório para quem só quer trazer o ficheiro do mês.
                        onNavegarParaImportarEscala = {
                            navController.navigate("mais/importar-pdf")
                        },
                        onNavegarParaMarcarAusencia = { epochDay ->
                            navController.navigate("escala/ausencia/nova?dataInicio=$epochDay")
                        },
                        onNavegarParaRegistoReal = { epochDay ->
                            navController.navigate("horario/dia/$epochDay")
                        },
                        // A barra inferior sai enquanto se escolhem dias e volta ao sair do modo.
                        onModoSelecaoMudou = { ativo -> modoSelecaoNaEscala = ativo }
                    )
                }
                composable(Destino.HORARIO.rota) {
                    HorarioScreen(
                        onNavegarParaEditarDiaReal = { epochDay ->
                            navController.navigate("horario/dia/$epochDay")
                        }
                    )
                }
                composable(Destino.TURNOS.rota) {
                    TurnosScreen(
                        onNavegarParaEditorTipoTurno = { id ->
                            if (id == null || id == 0L) {
                                navController.navigate("turnos/tipo/novo")
                            } else {
                                navController.navigate("turnos/tipo/$id")
                            }
                        },
                        onNavegarParaEditorRotacao = { id ->
                            if (id == null || id == 0L) {
                                navController.navigate("turnos/rotacao/nova")
                            } else {
                                navController.navigate("turnos/rotacao/$id")
                            }
                        },
                        onNavegarParaAplicarRotacao = { id ->
                            navController.navigate("turnos/rotacao/$id/aplicar")
                        }
                    )
                }
                composable(Destino.MAIS.rota) {
                    MaisScreen(
                        onNavegarParaContrato = { navController.navigate("contrato") },
                        onNavegarParaAusencias = { navController.navigate("ausencias") },
                        onNavegarParaImportarPdf = { navController.navigate("mais/importar-pdf") },
                        onNavegarParaRecibo = { navController.navigate("mais/recibo") },
                        onNavegarParaSimuladorIrs = { navController.navigate("mais/simulador-irs") },
                        onNavegarParaBackups = { navController.navigate("mais/backups") },
                        onNavegarParaAtualizacoes = { navController.navigate("mais/atualizacoes") },
                        onNavegarParaAcerca = { navController.navigate("mais/acerca") }
                    )
                }

                composable("mais/importar-pdf") {
                    ImportacaoScreen(
                        onVoltar = { navController.popBackStack() }
                    )
                }

                composable("mais/recibo") {
                    ConferenciaReciboScreen(
                        onVoltar = { navController.popBackStack() }
                    )
                }

                composable("mais/simulador-irs") {
                    SimuladorIrsScreen(
                        onVoltar = { navController.popBackStack() },
                        // A situação familiar e a região vêm do Contrato: o «Editar» do resumo
                        // leva lá em vez de as duplicar no simulador.
                        onEditarContrato = { navController.navigate("contrato") }
                    )
                }

                composable("mais/backups") {
                    BackupsScreen(
                        onVoltar = { navController.popBackStack() }
                    )
                }

                composable("mais/atualizacoes") {
                    VerificarAtualizacoesScreen(
                        onVoltar = { navController.popBackStack() }
                    )
                }

                composable("mais/acerca") {
                    AcercaScreen(
                        onVoltar = { navController.popBackStack() }
                    )
                }

                composable("contrato") {
                    ContratoScreen(
                        ehPrimeiroArranque = false,
                        onVoltar = { navController.popBackStack() }
                    )
                }

                composable("ausencias") {
                    AusenciasScreen(
                        onNavegarParaCriarAusencia = {
                            navController.navigate("escala/ausencia/nova")
                        },
                        onNavegarParaEditarAusencia = { id ->
                            navController.navigate("escala/ausencia/$id")
                        }
                    )
                }

                // Rotas de ecrã completo para Ausências
                composable(
                    route = "escala/ausencia/nova?dataInicio={dataInicio}",
                    arguments = listOf(
                        navArgument("dataInicio") {
                            type = NavType.LongType
                            defaultValue = -1L
                        }
                    )
                ) { backStackEntry ->
                    val inicio = backStackEntry.arguments?.getLong("dataInicio")?.takeIf { it != -1L }
                    EditorAusenciaScreen(
                        ausenciaId = 0L,
                        dataInicioInicialEpochDay = inicio,
                        onVoltar = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "escala/ausencia/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType })
                ) { backStackEntry ->
                    val id = backStackEntry.arguments?.getLong("id") ?: 0L
                    EditorAusenciaScreen(
                        ausenciaId = id,
                        onVoltar = { navController.popBackStack() }
                    )
                }

                // Rotas de ecrã completo para Tipos de Turno
                composable("turnos/tipo/novo") {
                    EditorTipoTurnoScreen(
                        tipoId = 0L,
                        onVoltar = { navController.popBackStack() }
                    )
                }
                composable(
                    route = "turnos/tipo/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType })
                ) { backStackEntry ->
                    val id = backStackEntry.arguments?.getLong("id") ?: 0L
                    EditorTipoTurnoScreen(
                        tipoId = id,
                        onVoltar = { navController.popBackStack() }
                    )
                }

                // Rotas de ecrã completo para Rotações
                composable("turnos/rotacao/nova") {
                    EditorRotacaoScreen(
                        rotacaoId = 0L,
                        onVoltar = { navController.popBackStack() }
                    )
                }
                composable(
                    route = "turnos/rotacao/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType })
                ) { backStackEntry ->
                    val id = backStackEntry.arguments?.getLong("id") ?: 0L
                    EditorRotacaoScreen(
                        rotacaoId = id,
                        onVoltar = { navController.popBackStack() }
                    )
                }
                composable(
                    route = "turnos/rotacao/{id}/aplicar",
                    arguments = listOf(navArgument("id") { type = NavType.LongType })
                ) { backStackEntry ->
                    val id = backStackEntry.arguments?.getLong("id") ?: 0L
                    AplicarRotacaoScreen(
                        rotacaoId = id,
                        onVoltar = { navController.popBackStack() }
                    )
                }

                // Rotas de ecrã completo para Horário (DiaReal)
                composable(
                    route = "horario/dia/{epochDay}",
                    arguments = listOf(navArgument("epochDay") { type = NavType.LongType })
                ) { backStackEntry ->
                    val epochDay = backStackEntry.arguments?.getLong("epochDay") ?: 0L
                    EditorDiaRealScreen(
                        epochDay = epochDay,
                        onVoltar = { navController.popBackStack() }
                    )
                }
                composable(
                    route = "horario/dia/{epochDay}/editar",
                    arguments = listOf(navArgument("epochDay") { type = NavType.LongType })
                ) { backStackEntry ->
                    val epochDay = backStackEntry.arguments?.getLong("epochDay") ?: 0L
                    EditorDiaRealScreen(
                        epochDay = epochDay,
                        onVoltar = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
