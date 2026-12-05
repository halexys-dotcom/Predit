package pt.haconnect.predit.ui.turnos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.TipoTurnoRepository
import pt.haconnect.predit.domain.calc.duracaoMinutos
import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.calc.pausaMaiorDoQueOTrabalho
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno
import pt.haconnect.predit.ui.notificacoes.AgendadorAvisos

/**
 * 12c D — paleta de 24 cores, e a única definição das cores que a app sabe gravar.
 *
 * v2.6 (fase 4) — voltou a ser também a grelha do editor de turnos: as 24 de [CORES_DO_EDITOR] são
 * estas mesmas, pela mesma ordem, em três linhas de oito.
 */
val PALETA_CORES = listOf(
    // Linha 1 — vermelhos, laranjas, amarelos
    0xFFC62828L, // vermelho escuro
    0xFFE53935L, // vermelho
    0xFFEF6C00L, // laranja escuro
    0xFFFB8C00L, // laranja
    0xFFF9A825L, // amarelo escuro
    0xFFFDD835L, // amarelo
    0xFF827717L, // azeitona
    0xFF9E9D24L, // verde-lima escuro

    // Linha 2 — verdes, teals, azuis claros
    0xFF2E7D32L, // verde escuro
    0xFF43A047L, // verde
    0xFF00897BL, // teal escuro
    0xFF00ACC1L, // ciano
    0xFF0288D1L, // azul claro escuro
    0xFF039BE5L, // azul claro
    0xFF3949ABL, // índigo
    0xFF5E35B1L, // roxo escuro

    // Linha 3 — roxos, rosas, neutros
    0xFF8E24AAL, // roxo
    0xFFAB47BCL, // lilás
    0xFFC2185BL, // rosa escuro
    0xFFD81B60L, // rosa
    0xFF6D4C41L, // castanho
    0xFF546E7AL, // azul-acinzentado
    0xFF37474FL, // cinza escuro
    0xFF212121L  // quase preto
)

fun CategoriaTurno.nomeFormatado(): String {
    return when (this) {
        CategoriaTurno.TRABALHO -> "Trabalho"
        CategoriaTurno.FOLGA -> "Folga"
        CategoriaTurno.FERIAS -> "Férias"
        CategoriaTurno.BAIXA -> "Baixa"
        CategoriaTurno.FERIADO -> "Feriado"
    }
}

/**
 * Editor de um tipo de turno (novo quando [tipoId] é 0, senão o turno com esse id).
 *
 * v2.6 (fase 4) — a ordem do ecrã passou a ser a da maqueta: nome, horário com a duração à vista,
 * cor, pré-visualização, e as opções que quase ninguém muda recolhidas no fim ("Opções avançadas":
 * abreviatura, emoji, pausa, categoria e ativo). O "Guardar" saiu da barra do topo e passou a ser
 * uma pílula fixa em baixo — só há um sítio para gravar, e é o que o polegar alcança.
 *
 * O que não mudou: as validações (nome, abreviatura obrigatória até 6 letras, horário válido,
 * pausa que não engole o turno), o diálogo de descartar alterações, o reagendamento dos avisos ao
 * gravar e o `salvarTipoTurno` do ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorTipoTurnoScreen(
    tipoId: Long,
    onVoltar: () -> Unit
) {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val turnosViewModel: TurnosViewModel = viewModel(
        factory = TurnosViewModel.Factory(TipoTurnoRepository(db.tipoTurnoDao()))
    )

    val tiposTurno by turnosViewModel.tiposTurno.collectAsState()

    val editando = tipoId != 0L

    // As cores que os outros turnos ativos usam. O turno em edição conta de fora: a cor dele é a
    // dele, e é o contorno (não o pontinho) que a marca na grelha.
    val coresEmUso = remember(tiposTurno, tipoId) {
        coresEmUsoPorOutrosTurnos(tiposTurno, turnoEmEdicaoId = tipoId)
    }

    // Cor sugerida num turno novo: a primeira das 24 que nenhum turno ativo usa.
    val primeiraCorLivre = remember(coresEmUso) { corSugerida(coresEmUso.keys) }

    var nome by rememberSaveable { mutableStateOf("") }
    var abreviatura by rememberSaveable { mutableStateOf("") }
    // A sugestão do nome escreve na abreviatura enquanto o utilizador não lhe tocar. Num turno já
    // gravado começa desligada: a abreviatura que ele tem não se sobrepõe a nada.
    var abreviaturaTocada by rememberSaveable { mutableStateOf(editando) }
    var emoji by rememberSaveable { mutableStateOf("") }
    var categoria by rememberSaveable { mutableStateOf(CategoriaTurno.TRABALHO) }
    var cor by rememberSaveable { mutableStateOf(primeiraCorLivre) }
    var corTocada by rememberSaveable { mutableStateOf(editando) }
    var ativo by rememberSaveable { mutableStateOf(true) }
    var opcoesAvancadasAbertas by rememberSaveable { mutableStateOf(false) }

    var inicioHoraTexto by rememberSaveable { mutableStateOf("13:00") }
    var fimHoraTexto by rememberSaveable { mutableStateOf("21:00") }
    var pausaMinTexto by rememberSaveable { mutableStateOf("0") }

    var carregado by remember { mutableStateOf(false) }
    var mostrarDialogoDescartar by remember { mutableStateOf(false) }

    var nomeInicial by rememberSaveable { mutableStateOf("") }
    var abreviaturaInicial by rememberSaveable { mutableStateOf("") }
    var emojiInicial by rememberSaveable { mutableStateOf("") }
    var categoriaInicial by rememberSaveable { mutableStateOf(CategoriaTurno.TRABALHO) }
    var corInicial by rememberSaveable { mutableStateOf(primeiraCorLivre) }
    var ativoInicial by rememberSaveable { mutableStateOf(true) }
    var inicioHoraTextoInicial by rememberSaveable { mutableStateOf("13:00") }
    var fimHoraTextoInicial by rememberSaveable { mutableStateOf("21:00") }
    var pausaMinTextoInicial by rememberSaveable { mutableStateOf("0") }

    // A sugestão de cor chega depois do primeiro desenho (os tipos vêm da BD): enquanto o
    // utilizador não escolher uma, a do turno novo acompanha a primeira livre — e a cor inicial
    // acompanha-a, para que sair do ecrã sem mexer em nada não peça para descartar alterações.
    LaunchedEffect(primeiraCorLivre, editando) {
        if (!editando && !corTocada) {
            cor = primeiraCorLivre
            corInicial = primeiraCorLivre
        }
    }

    LaunchedEffect(tipoId, tiposTurno) {
        if (!carregado) {
            if (tipoId == 0L) {
                carregado = true
            } else {
                val tipoExistente = tiposTurno.find { it.id == tipoId }
                if (tipoExistente != null) {
                    nome = tipoExistente.nome
                    nomeInicial = tipoExistente.nome
                    abreviatura = tipoExistente.abreviatura
                    abreviaturaInicial = tipoExistente.abreviatura
                    emoji = tipoExistente.emoji ?: ""
                    emojiInicial = tipoExistente.emoji ?: ""
                    categoria = tipoExistente.categoria
                    categoriaInicial = tipoExistente.categoria
                    cor = tipoExistente.cor
                    corInicial = tipoExistente.cor
                    ativo = tipoExistente.ativo
                    ativoInicial = tipoExistente.ativo

                    val inicioFmt = formatarHoraMin(tipoExistente.inicioMin)
                    inicioHoraTexto = inicioFmt
                    inicioHoraTextoInicial = inicioFmt

                    val fimFmt = formatarHoraMin(tipoExistente.fimMin)
                    fimHoraTexto = fimFmt
                    fimHoraTextoInicial = fimFmt

                    val pausaFmt = tipoExistente.pausaMin.toString()
                    pausaMinTexto = pausaFmt
                    pausaMinTextoInicial = pausaFmt
                    carregado = true
                }
            }
        }
    }

    val temAlteracoes = nome != nomeInicial ||
            abreviatura != abreviaturaInicial ||
            emoji != emojiInicial ||
            categoria != categoriaInicial ||
            cor != corInicial ||
            ativo != ativoInicial ||
            inicioHoraTexto != inicioHoraTextoInicial ||
            fimHoraTexto != fimHoraTextoInicial ||
            pausaMinTexto != pausaMinTextoInicial

    fun tentarSair() {
        if (temAlteracoes) {
            mostrarDialogoDescartar = true
        } else {
            onVoltar()
        }
    }

    BackHandler {
        tentarSair()
    }

    val inicioMin = parseHorarioParaMinutos(inicioHoraTexto) ?: 0
    val fimMin = parseHorarioParaMinutos(fimHoraTexto) ?: 0
    val pausaMin = pausaMinTexto.toIntOrNull() ?: 0
    val horasLegiveis = parseHorarioParaMinutos(inicioHoraTexto) != null &&
            parseHorarioParaMinutos(fimHoraTexto) != null

    val ehTrabalho = categoria == CategoriaTurno.TRABALHO
    val duracaoCalculadaMin = if (ehTrabalho) duracaoMinutos(inicioMin, fimMin, pausaMin) else 0

    // Uma pausa maior do que a presença é um engano de escrita, e o campo vive nas opções
    // avançadas: o aviso tem de se ver lá dentro, e a secção abre-se sozinha para ele aparecer.
    val pausaMaiorQueOTurno = ehTrabalho && horasLegiveis &&
            pausaMaiorDoQueOTrabalho(inicioMin, fimMin, pausaMin)

    val nomeValido = nome.trim().isNotEmpty()
    val abreviaturaValida = abreviatura.trim().isNotEmpty() &&
            abreviatura.trim().length <= MAX_ABREVIATURA
    // Como antes da fase 4: sem horário legível, com início igual ao fim ou com duração zero o
    // turno de trabalho não se grava (a pausa que engole o turno dá duração 0 e cai aqui também).
    val horarioValido = !ehTrabalho || (horasLegiveis && inicioMin != fimMin && duracaoCalculadaMin > 0)

    val formValido = nomeValido && abreviaturaValida && horarioValido

    // Um erro escondido dentro das opções recolhidas é um ecrã que não grava sem dizer porquê:
    // a secção abre-se sozinha para ele se ver (a pausa que engole o turno, ou a abreviatura que
    // ficou por preencher porque o nome só tinha palavras ignoradas).
    val erroNasOpcoes = pausaMaiorQueOTurno || (nome.isNotEmpty() && !abreviaturaValida)

    LaunchedEffect(erroNasOpcoes) {
        if (erroNasOpcoes) opcoesAvancadasAbertas = true
    }

    fun gravar() {
        turnosViewModel.salvarTipoTurno(
            TipoTurno(
                id = tipoId,
                nome = nome.trim(),
                abreviatura = abreviatura.trim(),
                cor = cor,
                emoji = emoji.trim().ifEmpty { null },
                inicioMin = if (ehTrabalho) inicioMin else 0,
                fimMin = if (ehTrabalho) fimMin else 0,
                pausaMin = if (ehTrabalho) pausaMin else 0,
                categoria = categoria,
                ativo = ativo
            )
        ) {
            // As horas do turno mudaram: todos os avisos marcados para ele estão com as horas antigas.
            AgendadorAvisos.reagendarEmSegundoPlano(context)
            onVoltar()
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editando) "Editar turno" else "Novo turno",
                        // Fase 18d: 16 sp sem bold — todas as barras da app com o mesmo tamanho
                        // visual.
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { tentarSair() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                scrollBehavior = scrollBehavior
            )
        },
        bottomBar = {
            BarraGuardarTurno(habilitado = formValido, onGravar = { gravar() })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = nome,
                onValueChange = { novo ->
                    nome = novo
                    // A abreviatura acompanha o nome até o utilizador lhe tocar.
                    if (!abreviaturaTocada) abreviatura = abreviaturaSugerida(novo)
                },
                label = { Text("Nome") },
                singleLine = true,
                isError = !nomeValido && nome.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            )

            if (ehTrabalho) {
                Secao(titulo = "Horário") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = inicioHoraTexto,
                            onValueChange = { inicioHoraTexto = it },
                            label = { Text("Início") },
                            placeholder = { Text("HH:mm") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = fimHoraTexto,
                            onValueChange = { fimHoraTexto = it },
                            label = { Text("Fim") },
                            placeholder = { Text("HH:mm") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    BarraDuracao(minutos = maxOf(0, duracaoCalculadaMin))
                }
            }

            Secao(titulo = "Cor") {
                GrelhaDeCores(
                    corSelecionada = cor,
                    coresEmUso = coresEmUso.keys,
                    onEscolher = { escolhida ->
                        cor = escolhida
                        corTocada = true
                    }
                )

                // O aviso de sempre, agora discreto: não bloqueia nada, só diz que dois turnos vão
                // ficar com a mesma cor no calendário — que pode ser exatamente o que se quer.
                coresEmUso[cor]?.let { nomeDoOutroTurno ->
                    Text(
                        text = "Esta cor já está a ser usada pelo turno \"$nomeDoOutroTurno\".",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            CartaoPreVisualizacao(
                cor = cor,
                texto = emoji.trim().ifEmpty { abreviatura.trim() }.ifEmpty { "?" }
            )

            OpcoesAvancadas(
                aberto = opcoesAvancadasAbertas,
                onAlternar = { opcoesAvancadasAbertas = !opcoesAvancadasAbertas }
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = abreviatura,
                        onValueChange = { texto ->
                            if (texto.length <= MAX_ABREVIATURA) {
                                abreviatura = texto
                                // A partir daqui a sugestão do nome cala-se.
                                abreviaturaTocada = true
                            }
                        },
                        label = { Text("Abreviatura (máx. 6)") },
                        singleLine = true,
                        isError = !abreviaturaValida && abreviatura.isNotEmpty(),
                        supportingText = if (!abreviaturaValida) {
                            { Text("Obrigatória, até 6 letras.") }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { emoji = it },
                        label = { Text("Emoji") },
                        singleLine = true,
                        modifier = Modifier.width(104.dp)
                    )
                }

                if (ehTrabalho) {
                    OutlinedTextField(
                        value = pausaMinTexto,
                        onValueChange = { pausaMinTexto = it },
                        label = { Text("Pausa (minutos)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = pausaMaiorQueOTurno,
                        supportingText = if (pausaMaiorQueOTurno) {
                            { Text("A pausa é maior do que o tempo de trabalho.") }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }


                Text(
                    text = "Categoria",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoriaTurno.entries.chunked(2).forEach { linhaCategorias ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            linhaCategorias.forEach { cat ->
                                FilterChip(
                                    selected = categoria == cat,
                                    onClick = { categoria = cat },
                                    label = {
                                        Text(cat.nomeFormatado(), softWrap = false, maxLines = 1)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (linhaCategorias.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Estado do tipo de turno",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (ativo) "Ativo" else "Inativo",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (ativo) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                        Switch(
                            checked = ativo,
                            onCheckedChange = { ativo = it }
                        )
                    }
                }
            }

            // O último pedaço de scroll: o botão fixo não tapa a última linha de conteúdo.
            Spacer(modifier = Modifier.height(8.dp))
        }
    }


    if (mostrarDialogoDescartar) {
        AlertDialog(
            onDismissRequest = { mostrarDialogoDescartar = false },
            title = { Text("Descartar alterações?") },
            text = { Text("Existem alterações não guardadas. Deseja sair sem guardar?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        mostrarDialogoDescartar = false
                        onVoltar()
                    }
                ) {
                    Text("Descartar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarDialogoDescartar = false }) {
                    Text("Continuar a editar")
                }
            }
        )
    }
}

/**
 * Título de secção do formulário ("Horário", "Cor"), com o que vem por baixo.
 * 14 sp a negrito e a cor de `onSurfaceVariant`, como os títulos de cartão do resto da app.
 */
@Composable
private fun Secao(
    titulo: String,
    conteudo: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        conteudo()
    }
}

/**
 * A barra só de leitura debaixo das horas: "Duração" à esquerda e o valor em destaque à direita.
 *
 * Não é um campo: a duração sai das horas e da pausa, e escrevê-la à mão seria uma terceira
 * verdade. Fica em `surfaceVariant` com cantos de 12 dp, como a caixa que já existia — mas sem o
 * "calculada:" no rótulo, que já se percebe.
 */
@Composable
private fun BarraDuracao(minutos: Int) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 52.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Duração",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatarHoraMin(minutos),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}


/**
 * A grelha de cores: as 24 da paleta de [CORES_DO_EDITOR], oito por linha em três linhas, como no
 * editor estável.
 *
 * Duas marcas, e cada uma diz uma coisa: o **contorno** é a cor escolhida para o turno que está a
 * ser editado; o **pontinho** ao centro é uma cor que outro turno ativo já usa. O próprio turno em
 * edição nunca leva pontinho — a cor dele é a que está debaixo do contorno. O aviso por escrito
 * aparece por baixo da grelha, discreto, e não bloqueia: dois turnos da mesma cor é uma escolha
 * legítima.
 *
 * Um turno antigo pode ter uma cor fora das 24 (a paleta foi mudando ao longo das versões). Essa
 * cor não se perde: aparece como bolinha extra, por baixo da grelha e já escolhida — gravar o turno
 * sem lhe tocar mantém exatamente a cor que ele tem.
 */
@Composable
private fun GrelhaDeCores(
    corSelecionada: Long,
    coresEmUso: Set<Long>,
    onEscolher: (Long) -> Unit
) {
    val paleta = CORES_DO_EDITOR.map { it.hex }
    val cores = if (corSelecionada in paleta) paleta else paleta + corSelecionada

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cores.chunked(CORES_POR_LINHA).forEach { linha ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                linha.forEach { hex ->
                    BolinhaDeCor(
                        hex = hex,
                        selecionada = hex == corSelecionada,
                        comPontinho = mostraPontinho(hex, coresEmUso, corSelecionada),
                        onEscolher = { onEscolher(hex) },
                        // A célula leva o peso da linha e 48 dp de altura: a bolinha tem 38 dp, mas
                        // quem recebe o toque é a célula inteira. Oito por linha é o que a maqueta
                        // pede; num telemóvel a célula fica mais estreita do que alta, e é a altura
                        // que garante os 48 dp mínimos do alvo de toque.
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(CORES_POR_LINHA - linha.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Uma bolinha: 38 dp de cor, o pontinho ao centro quando outro turno usa a cor, e um contorno de
 * 2 dp (com folga) quando está escolhida.
 */
@Composable
private fun BolinhaDeCor(
    hex: Long,
    selecionada: Boolean,
    comPontinho: Boolean,
    onEscolher: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nome = nomeDaCor(hex) ?: "atual do turno"

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = when {
                    selecionada -> "Cor $nome, escolhida"
                    comPontinho -> "Cor $nome, já usada por outro turno"
                    else -> "Cor $nome"
                }
            }
            .clickable(onClick = onEscolher),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .then(
                    if (selecionada) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .padding(if (selecionada) 5.dp else 0.dp)
                .clip(CircleShape)
                .background(Color(hex)),
            contentAlignment = Alignment.Center
        ) {
            if (comPontinho) {
                // Da cor da superfície (branco no tema claro): lê-se em qualquer das 24, do quase
                // preto ao amarelo.
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                )
            }
        }
    }
}


/**
 * O cartão da pré-visualização: o chip que o calendário desenha — a abreviatura (ou o emoji, quando
 * o há) sobre a cor do turno, com o canto arredondado — e a legenda que explica o que ali está.
 */
@Composable
private fun CartaoPreVisualizacao(cor: Long, texto: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .widthIn(min = 58.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(cor))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = texto,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = calcularCorTexto(cor),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "Assim aparece no calendário",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * As opções que quase nunca se mudam — abreviatura, emoji, pausa, categoria e ativo — recolhidas no
 * fim do formulário (v2.6, fase 4).
 *
 * A linha é o cabeçalho e o botão ao mesmo tempo: título, seta (▸ aberta, ▾ fechada) e, por baixo,
 * a legenda que diz o que lá dentro está — recolhida, "Opções avançadas" sozinha não dizia se valia
 * a pena abrir. Abre-se sozinha quando uma validação falha lá dentro (ver a pausa maior do que o
 * turno), porque um erro escondido é um ecrã que não grava sem dizer porquê.
 */
@Composable
private fun OpcoesAvancadas(
    aberto: Boolean,
    onAlternar: () -> Unit,
    conteudo: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(onClick = onAlternar)
                .testTag("opcoes-avancadas-turno"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Opções avançadas",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Abreviatura, emoji, pausa, categoria e ativo",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.outline
                )
            }

            Icon(
                imageVector = if (aberto) {
                    Icons.Default.KeyboardArrowDown
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                },
                contentDescription = if (aberto) {
                    "Recolher opções avançadas"
                } else {
                    "Abrir opções avançadas"
                },
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (aberto) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                conteudo()
            }
        }
    }
}


/**
 * O "Guardar turno" fixo em baixo: largura toda, pílula, 56 dp de altura e o texto a negrito, nas
 * cores `primary` do tema. `Scaffold` reserva-lhe a altura no conteúdo, e o `navigationBarsPadding`
 * tira-o de cima da barra de gestos.
 *
 * Desativado enquanto o formulário não estiver válido, como o "Guardar" da barra do topo era antes
 * da fase 4 — a diferença é que agora só há um sítio para gravar, e é o que o polegar alcança.
 */
@Composable
private fun BarraGuardarTurno(
    habilitado: Boolean,
    onGravar: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Button(
                onClick = onGravar,
                enabled = habilitado,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("guardar-turno")
            ) {
                Text(
                    text = "Guardar turno",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** "HH:mm" → minutos desde a meia-noite; `null` quando o texto não é uma hora válida. */
private fun parseHorarioParaMinutos(texto: String): Int? {
    val partes = texto.trim().split(":")
    if (partes.size != 2) return null
    val h = partes[0].toIntOrNull() ?: return null
    val m = partes[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}
