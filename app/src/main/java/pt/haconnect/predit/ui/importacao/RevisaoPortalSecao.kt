package pt.haconnect.predit.ui.importacao

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import pt.haconnect.predit.domain.importacao.CODIGO_SEM_HORARIO
import pt.haconnect.predit.domain.importacao.DestinoCodigo
import pt.haconnect.predit.domain.importacao.DiaRevisao
import pt.haconnect.predit.domain.importacao.TipoDiaPortal
import pt.haconnect.predit.domain.importacao.tipoDoDiaDeRevisao
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno
import pt.haconnect.predit.ui.turnos.BadgeStatus
import pt.haconnect.predit.ui.turnos.CelulaTipoTurno
import pt.haconnect.predit.ui.turnos.calcularCorTexto
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Quanto da cor do tipo entra no fundo do cartão do dia.
 *
 * A cor é a do catálogo ([TipoTurno.cor]) mas não o cartão inteiro: a 22% (o mesmo tratamento do
 * fundo de um feriado no calendário) o dia distingue-se à distância e o texto continua legível nos
 * dois temas. A cor cheia fica no selo da abreviatura, para ninguém ter de adivinhar qual é.
 */
private const val ALFA_FUNDO_DO_TIPO = 0.22f

/** `30/11`: a data no título do seletor de um dia sem horário. */
private val FORMATO_DIA_MES: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

/**
 * Uma linha do cartão de ajuda.
 *
 * [negritos] são os nomes que o utilizador vê no ecrã de origem — "Schedule", "Print", o botão do
 * Predit — que ficam a negrito para se encontrarem de relance; o resto fica no peso normal.
 */
private data class LinhaAjuda(val texto: String, val negritos: List<String> = emptyList())

/**
 * Os passos do cartão de ajuda, pela ordem em que acontecem no telemóvel.
 *
 * O caminho normal é o PDF gerado pela própria Planete Pocket; o `.mht` do portal antigo fica na
 * "Alternativa" do fim, porque só serve a quem não conseguir gerar o PDF.
 */
private val PASSOS_DO_FICHEIRO = listOf(
    LinhaAjuda(
        texto = "Abre a Planete Pocket e entra em Schedule (ou Planeamento).",
        negritos = listOf("Schedule")
    ),
    LinhaAjuda(
        texto = "No fundo da página, em Schedule print, escolhe o mês e o ano e toca em Print.",
        negritos = listOf("Schedule print", "Print")
    ),
    LinhaAjuda(texto = "Guarda o PDF."),
    LinhaAjuda(
        texto = "Volta ao Predit, toca em Importar escala em formato PDF e abre o ficheiro na " +
            "pasta Transferências.",
        negritos = listOf("Importar escala em formato PDF", "Transferências")
    )
)

/** A alternativa ao PDF: guardar a página do portal antigo no Chrome e importar o `.mht`. */
private const val ALTERNATIVA_MHT =
    "Se não conseguires gerar o PDF, podes guardar a página do portal antigo no Chrome e importar " +
        "o ficheiro .mht."

/** A linha com o número do passo à frente e os nomes de [LinhaAjuda.negritos] a negrito. */
private fun LinhaAjuda.comoPasso(numero: Int): AnnotatedString = buildAnnotatedString {
    val prefixo = "$numero. "
    append(prefixo)
    append(texto)
    negritos.forEach { nome ->
        var inicio = texto.indexOf(nome)
        while (inicio >= 0) {
            addStyle(
                SpanStyle(fontWeight = FontWeight.Bold),
                prefixo.length + inicio,
                prefixo.length + inicio + nome.length
            )
            inicio = texto.indexOf(nome, inicio + nome.length)
        }
    }
}

/**
 * O cartão "Como obter o ficheiro", fechado por omissão.
 *
 * Fechado porque quem já sabe o caminho não precisa dele em todos os ecrãs; aberto a um toque,
 * porque quem não sabe não tem como adivinhar que o PDF sai do fundo da página da Planete Pocket.
 */
@Composable
fun CartaoComoObter(modifier: Modifier = Modifier) {
    var aberto by remember { mutableStateOf(false) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            TextButton(
                onClick = { aberto = !aberto },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Info, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Como obter o ficheiro",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }

            if (aberto) {
                Column(
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PASSOS_DO_FICHEIRO.forEachIndexed { indice, linha ->
                        Text(
                            text = linha.comoPasso(indice + 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic
                                )
                            ) {
                                append("Alternativa: ")
                            }
                            append(ALTERNATIVA_MHT)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * O ecrã de revisão da página do portal.
 *
 * Uma linha por dia: a data, o que o portal diz e, ao lado, o que a escala previa — com os dias em
 * que os dois não coincidem destacados. Os dias passados existem (a empresa mostra o mês inteiro)
 * mas vêm desmarcados, e o filtro "Mostrar só a partir de hoje" está ligado por omissão: quem
 * importa a página a meio do mês não quer 15 dias já vividos à frente.
 */
@Composable
fun RevisaoPortalSecao(
    estado: ImportacaoUiState,
    onAlternarDia: (Long) -> Unit,
    onDefinirFiltroHoje: (Boolean) -> Unit,
    onAbrirCodigo: (String, Long) -> Unit,
    onFecharCodigo: () -> Unit,
    onEscolherDestino: (String, DestinoCodigo) -> Unit
) {
    val formatterData = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = estado.nomeFicheiro ?: "Página do portal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "${estado.numDiasMarcados} de ${estado.revisao.size} dias marcados",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // As semanas que não se conseguiram ler: sem elas, o dia desaparecia da lista em silêncio.
        if (estado.avisosPortal.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    estado.avisosPortal.forEach { aviso ->
                        Text(
                            text = "• $aviso",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = estado.soAPartirDeHoje,
                onCheckedChange = onDefinirFiltroHoje
            )
            Text(
                text = "Mostrar só a partir de hoje",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // `Column` e não `LazyColumn`: isto já vive dentro do scroll do ecrã, e um componente com
        // scroll próprio não pode ser medido dentro de outro. Um mês são ~31 cartões.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            estado.diasVisiveis.forEach { linha ->
                LinhaDiaRevisao(
                    linha = linha,
                    tipos = estado.tiposTurno,
                    formatterData = formatterData,
                    onAlternarDia = onAlternarDia,
                    onAbrirCodigo = onAbrirCodigo
                )
            }
        }

        if (estado.diasVisiveis.isEmpty()) {
            Text(
                text = "Não há dias para mostrar com este filtro. Desliga o \"Mostrar só a partir " +
                    "de hoje\" para veres os dias passados da página.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    val codigoAberto = estado.codigoAEscolher
    if (codigoAberto != null) {
        DialogoEscolhaCodigo(
            codigo = codigoAberto,
            // Um dia sem horário pergunta-se pelo dia ("O dia 30/11 não tem horário"), e não por um
            // código que só existe dentro da app.
            data = estado.diaAEscolher?.let(LocalDate::ofEpochDay),
            tipos = estado.tiposTurno,
            onEscolher = { destino -> onEscolherDestino(codigoAberto, destino) },
            onFechar = onFecharCodigo
        )
    }
}

/**
 * Uma linha do ecrã de revisão.
 *
 * A data, o que o portal diz e o que a escala previa. O cartão pinta-se com a cor do tipo do
 * catálogo — o turno com estas horas, a folga, ou a ausência que o código passou a significar
 * ([tipoDoDiaDeRevisao]) — para que o dia tenha aqui a mesma cor que vai ter no calendário depois de
 * importado. Um código ainda por mapear fica com o fundo de aviso: é a única linha que pede uma
 * resposta. Os dias em que o portal e a escala prevista não coincidem levam o sinal `≠` na linha da
 * previsão (o fundo passou a ser do tipo, e não pode ser também o do aviso).
 */
@Composable
private fun LinhaDiaRevisao(
    linha: DiaRevisao,
    tipos: List<TipoTurno>,
    formatterData: DateTimeFormatter,
    onAlternarDia: (Long) -> Unit,
    onAbrirCodigo: (String, Long) -> Unit
) {
    val tipo = tipoDoDiaDeRevisao(linha, tipos)
    // Um código sem tipo é um pedido de resposta (ainda por mapear, ou mapeado para um tipo que já
    // não existe): fica com o fundo de aviso até haver uma cor da app para lhe dar.
    val semCorrespondencia = linha.dia.tipo == TipoDiaPortal.CODIGO && tipo == null
    val cores = when {
        semCorrespondencia -> CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )

        tipo != null -> CardDefaults.elevatedCardColors(
            containerColor = Color(tipo.cor).copy(alpha = ALFA_FUNDO_DO_TIPO),
            contentColor = MaterialTheme.colorScheme.onSurface
        )

        else -> CardDefaults.elevatedCardColors()
    }

    val data = LocalDate.ofEpochDay(linha.epochDay)
    val diaSemana = data.dayOfWeek
        .getDisplayName(TextStyle.SHORT, Locale("pt", "PT"))
        .uppercase()

    ElevatedCard(modifier = Modifier.fillMaxWidth(), colors = cores) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Um dia com duração mas sem hora de início e de fim não tem turno para gravar: fica
                // desmarcado e sem checkbox, e o aviso do cartão pede para o registar à mão.
                Checkbox(
                    checked = linha.incluido,
                    onCheckedChange = { onAlternarDia(linha.epochDay) },
                    enabled = linha.dia.tipo != TipoDiaPortal.SEM_HORARIO
                )
                Text(
                    text = data.format(formatterData),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = diaSemana,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.weight(1f))
                if (tipo != null) {
                    // A cor cheia, como no chip do calendário: é o que diz ao utilizador que este
                    // dia vai entrar na escala com o aspeto que ele já conhece.
                    BadgeStatus(
                        texto = tipo.abreviatura,
                        containerColor = Color(tipo.cor),
                        contentColor = calcularCorTexto(tipo.cor)
                    )
                }
                if (linha.temRegistoManual) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "registo teu",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Column(modifier = Modifier.padding(start = 8.dp)) {
                Text(
                    text = "Portal: ${linha.ditoPortal}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = (if (linha.diferenca) "≠ " else "") +
                        "Escala previa: ${linha.previsao.descricao}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (linha.diferenca) FontWeight.Bold else FontWeight.Normal,
                    color = if (linha.diferenca) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (linha.dia.aviso != null) {
                    Text(
                        text = "⚠ ${linha.dia.aviso}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            val codigo = linha.dia.codigo
            if (codigo != null) {
                TextButton(
                    onClick = { onAbrirCodigo(codigo, linha.epochDay) },
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    Text(
                        text = textoDoCodigo(codigo, linha.escolha, tipos),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/**
 * O que o código quer dizer, na linha do dia: a pergunta enquanto não tiver resposta, a
 * correspondência depois.
 *
 * Um dia sem horário ([CODIGO_SEM_HORARIO]) não tem um código do portal para mostrar: a linha
 * pergunta pelo dia e a resposta aparece como "Sem horário → Férias".
 */
private fun textoDoCodigo(
    codigo: String,
    escolha: DestinoCodigo?,
    tipos: List<TipoTurno>
): String {
    if (codigo == CODIGO_SEM_HORARIO) {
        return when (escolha) {
            null -> "Este dia não tem horário. Diz o que é…"
            DestinoCodigo.Ignorar -> "Sem horário → não entra na escala"
            is DestinoCodigo.Tipo ->
                "Sem horário → " + (rotuloDoTipo(tipos, escolha.tipoTurnoId) ?: "tipo apagado")
        }
    }

    return when (escolha) {
        null -> "O código $codigo corresponde a…"
        DestinoCodigo.Ignorar -> "$codigo → ignorar"
        is DestinoCodigo.Tipo ->
            "$codigo → " + (rotuloDoTipo(tipos, escolha.tipoTurnoId) ?: "tipo apagado")
    }
}

/**
 * O seletor do código.
 *
 * As opções saem do catálogo do utilizador — os tipos que **não** são de trabalho são as ausências
 * que ele criou (Férias, Baixa, ...) e a Folga — e não de uma lista escrita aqui: quem acrescentar
 * um tipo novo vê-o nesta lista sem ninguém tocar no código. Cada opção mostra o círculo com a cor do
 * tipo: é a cor que o cartão do dia vai passar a ter no momento em que ele escolher.
 *
 * Serve as duas perguntas da revisão: o código de uma página do portal (`FFERIAS`) e um dia que o
 * ficheiro não identificou ([CODIGO_SEM_HORARIO]) — esse pergunta-se pela data, porque não há código
 * nenhum para mostrar ao utilizador.
 *
 * Só os tipos ativos se oferecem — é a mesma regra do editor de ausências, e é também o que evita um
 * dia mapeado para um tipo desativado, que o calendário pinta de cinzento.
 */
@Composable
private fun DialogoEscolhaCodigo(
    codigo: String,
    data: LocalDate?,
    tipos: List<TipoTurno>,
    onEscolher: (DestinoCodigo) -> Unit,
    onFechar: () -> Unit
) {
    val ausencias = tipos.filter { it.ativo && it.categoria != CategoriaTurno.TRABALHO }
    val semHorario = codigo == CODIGO_SEM_HORARIO

    AlertDialog(
        onDismissRequest = onFechar,
        title = {
            Text(
                if (semHorario && data != null) {
                    "O dia ${data.format(FORMATO_DIA_MES)} não tem horário. A que corresponde?"
                } else {
                    "O código $codigo corresponde a…"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (semHorario) {
                    Text(
                        text = "O ficheiro traz a duração deste dia mas não o horário nem o código. " +
                            "A resposta vale só para este dia — o dia seguinte sem horário " +
                            "volta a ser perguntado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                ausencias.forEach { tipo ->
                    TextButton(
                        onClick = { onEscolher(DestinoCodigo.Tipo(tipo.id)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CelulaTipoTurno(
                            tipo = tipo,
                            tamanho = 20.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = listOfNotNull(tipo.emoji, tipo.nome).joinToString(" "),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                TextButton(
                    onClick = { onEscolher(DestinoCodigo.Ignorar) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ignorar (o dia não entra na escala)",
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (ausencias.isEmpty()) {
                    Text(
                        text = "Não tens tipos de ausência ativos no catálogo. Cria um em Turnos " +
                            "(Férias, Baixa, ...) e volta a importar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onFechar) { Text("Cancelar") }
        }
    )
}

/** O nome do tipo com o emoji, como o catálogo o mostra em Turnos. */
private fun rotuloDoTipo(tipos: List<TipoTurno>, tipoTurnoId: Long): String? =
    tipos.firstOrNull { it.id == tipoTurnoId }
        ?.let { tipo -> listOfNotNull(tipo.emoji, tipo.nome).joinToString(" ") }

