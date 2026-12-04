package pt.haconnect.predit.ui.mais

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.haconnect.predit.PreditApplication
import pt.haconnect.predit.data.repository.ContratoRepository
import pt.haconnect.predit.data.repository.ParametrosCCTRepository
import pt.haconnect.predit.data.repository.RubricaRepository
import pt.haconnect.predit.domain.model.milParaEuros
import pt.haconnect.predit.ui.turnos.TextoSemQuebra

/**
 * Fase 21d — simulador de IRS anual: projeção do ano a partir do histórico de recibos, com
 * tributação individual ou conjunta, mínimo de existência e deduções à coleta.
 *
 * O ecrã não faz contas: mostra o que o [SimuladorIrsViewModel] calcula com o motor
 * (domain/calc/IrsAnual.kt). O rendimento bruto do ano vem pré-preenchido com a projeção
 * (média mensal dos abonos guardados × 12; sem recibos, o valor base do CCT); quem quiser
 * simular outro cenário escreve lá o valor e o pré-preenchimento desliga-se até tocar em
 * «Repor». Para casado de 2 titulares há ainda o campo do cônjuge: preenchido, o cálculo passa
 * a ser em tributação conjunta (quociente conjugal).
 *
 * Fase 2 da 2.6 — a ordem inverteu-se. O resultado vem primeiro, num cartão com o que se paga ou
 * recebe (o valor sem sinal: a palavra já diz o sentido) e as duas parcelas de onde ele sai, uma por
 * linha ("IRS após deduções" e "Retido no ano"); as contas do ano ficam atrás de um botão, fechadas
 * por omissão, e escondem as linhas a 0,00 €. Por baixo vêm os campos — cada nota debaixo do campo
 * a que pertence — e, no fim, a situação familiar e a região, que não se editam aqui: vêm do
 * Contrato, e o «Editar» leva lá. O aviso legal fecha o ecrã.
 *
 * O abatimento do art. 70.º vem ligado por omissão e pode desligar-se no interruptor; as deduções
 * à coleta são opcionais (vazio = 0,00 €, o cenário mais conservador).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimuladorIrsScreen(
    modifier: Modifier = Modifier,
    onVoltar: () -> Unit = {},
    onEditarContrato: () -> Unit = {}
) {
    val context = LocalContext.current.applicationContext as PreditApplication
    val db = context.database

    val viewModel: SimuladorIrsViewModel = viewModel(
        factory = SimuladorIrsViewModel.Factory(
            reciboRepository = context.reciboRepository,
            contratoRepository = remember { ContratoRepository(db.contratoDao()) },
            parametrosCCTRepository = remember { ParametrosCCTRepository(db.parametrosCCTDao()) },
            rubricaRepository = remember { RubricaRepository(db.rubricaDao()) }
        )
    )

    val estado by viewModel.estado.collectAsState()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    TextoSemQuebra(
                        texto = "Simulador de IRS",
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
                }
            )
        }
    ) { padding ->
        if (estado.carregando) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {
                Text(
                    text = "A carregar os dados do contrato…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            ConteudoSimulador(
                estado = estado,
                viewModel = viewModel,
                onEditarContrato = onEditarContrato,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        }
    }
}

@Composable
private fun ConteudoSimulador(
    estado: SimuladorUiState,
    viewModel: SimuladorIrsViewModel,
    onEditarContrato: () -> Unit,
    modifier: Modifier = Modifier
) {
    // As contas abrem-se a pedido e o pedido sobrevive à rotação: quem está a ler os números não
    // os perde por virar o telemóvel.
    var contasAbertas by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CartaoResultado(
            estado = estado,
            contasAbertas = contasAbertas,
            onAlternarContas = { contasAbertas = !contasAbertas }
        )

        if (contasAbertas) {
            ContasDoAno(estado = estado)
        }

        Rotulo("Rendimento bruto anual (projeção)")
        OutlinedTextField(
            value = estado.rendimentoAnualTexto,
            onValueChange = viewModel::atualizarRendimentoAnual,
            label = { Text("€ por ano") },
            singleLine = true,
            isError = estado.resultado == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("simulador-rendimento")
        )
        OrigemDoRendimento(estado = estado, onRepor = viewModel::reporRendimento)
        Text(
            text = "${estado.numeroPagamentos} pagamentos anuais é o habitual. " +
                "O valor acima deve ser o total anual.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Casado de 2 titulares: com um valor aqui, o cálculo passa a ser em tributação
        // conjunta; vazio, é o cálculo individual de sempre.
        if (estado.estadoCivil == "CASADO" && estado.titulares == 2) {
            Rotulo("Rendimento bruto anual do cônjuge")
            OutlinedTextField(
                value = estado.rendimentoConjugeTexto,
                onValueChange = viewModel::atualizarRendimentoConjuge,
                label = { Text("€ por ano") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("simulador-rendimento-conjuge")
            )
            Text(
                text = "(opcional) — preenche só se quiseres simular a tributação conjunta; " +
                    "deixa vazio para cálculo individual.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Deduções à coleta: o utilizador introduz (não são automáticas). Vazio é 0,00 €.
        Rotulo("Deduções à coleta (opcional)")
        OutlinedTextField(
            value = estado.deducoesColetaTexto,
            onValueChange = viewModel::atualizarDeducoesColeta,
            label = { Text("€ por ano") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("simulador-deducoes-coleta")
        )
        Text(
            text = "Saúde, educação, PPR, despesas gerais. Deixa 0 para o cenário mais " +
                "conservador.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Art. 70.º: ligado por omissão, como nos simuladores da praça, mas desligável para
        // comparar com o cenário sem abatimento. O interruptor fecha os campos: é a última escolha
        // do cenário, depois do rendimento e das deduções.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Switch(
                checked = estado.aplicarMinimoExistencia,
                onCheckedChange = viewModel::atualizarAplicarMinimoExistencia,
                modifier = Modifier.testTag("simulador-minimo-existencia")
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = "Aplicar mínimo de existência (art. 70.º)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Reduz o rendimento coletável nos rendimentos mais baixos. Deixa de " +
                        "ter efeito acima de cerca de 15 900 €/ano.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        estado.aviso?.let { aviso ->
            Text(
                text = aviso,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // A situação familiar e a região vêm do Contrato: aqui só se leem, com o atalho para lá.
        ResumoDoContribuinte(estado = estado, onEditarContrato = onEditarContrato)

        Text(
            text = "Estimativa indicativa. Aplica o mínimo de existência (art. 70.º) e as " +
                "deduções à coleta que introduzires.\nTributação conjunta calculada pelo método " +
                "do quociente conjugal (art. 69.º CIRS).\nNão substitui as contas da AT.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * O resultado primeiro: o cartão responde à pergunta que traz alguém ao simulador — quanto pago
 * ou recebo? — antes de qualquer campo.
 *
 * A palavra (A PAGAR / A RECEBER) leva a cor do tema do caso, e o valor vem em letra grande. Por
 * baixo ficam as duas parcelas de onde ele sai, cada uma na sua linha — o IRS após as deduções e o
 * que já foi retido no ano —, em texto normal que quebra quando a letra do sistema cresce (nunca em
 * [TextoSemQuebra]: uma linha só cortava a legenda com reticências). As contas linha a linha
 * escondem-se atrás de um botão, fechado por omissão: quem só quer o número não tem de as ler. A
 * seta aponta para baixo com as contas fechadas e para cima quando abrem.
 *
 * Sem resultado (rendimento ou cônjuge inválidos) o cartão não inventa números: diz que falta um
 * valor válido e não mostra o botão das contas.
 */
@Composable
private fun CartaoResultado(
    estado: SimuladorUiState,
    contasAbertas: Boolean,
    onAlternarContas: () -> Unit
) {
    val resultado = estado.resultado
    val cinza = MaterialTheme.colorScheme.onSurfaceVariant
    val angulo by animateFloatAsState(
        targetValue = if (contasAbertas) 180f else 0f,
        label = "seta-contas-do-ano"
    )

    ElevatedCard(
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Ao entregares o IRS",
                style = MaterialTheme.typography.bodySmall,
                color = cinza
            )

            if (resultado == null) {
                TextoSemQuebra(
                    texto = "—",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Escreve um rendimento anual válido para veres as contas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cinza
                )
            } else {
                val aPagar = resultado.diferenca >= 0L
                val cor = if (aPagar) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextoSemQuebra(
                        texto = if (aPagar) "A PAGAR" else "A RECEBER",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cor
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    TextoSemQuebra(
                        texto = diferencaAbsolutaFormatada(resultado.diferenca),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = cor
                    )
                }

                Text(
                    text = "IRS após deduções ${resultado.coletaAposDeducoes.milParaEuros()}\n" +
                        "Retido no ano ${resultado.retencoesEfetuadas.milParaEuros()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cinza
                )

                OutlinedButton(
                    onClick = onAlternarContas,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("simulador-contas-do-ano")
                ) {
                    TextoSemQuebra(
                        texto = "Ver as contas do ano",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.rotate(angulo)
                    )
                }
            }
        }
    }
}

/**
 * As contas do ano, linha a linha, quando o utilizador as pede.
 *
 * Esconde as linhas a 0,00 €: um IRS Jovem que não se aplica, um abatimento que não houve e umas
 * retenções a zero não são informação — eram onze linhas para dois ou três números. O IRS devido e
 * o fecho das contas continuam a negrito, e o fecho leva a cor do caso (a pagar ou a receber).
 */
@Composable
private fun ContasDoAno(estado: SimuladorUiState) {
    val resultado = estado.resultado ?: return
    val aPagar = resultado.diferenca >= 0L
    val cor = if (aPagar) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        LinhaSeNaoZero("Rendimento bruto anual", resultado.rendimentoBruto)
        LinhaSeNaoZero(
            rotulo = if (estado.tributacaoConjunta) {
                "Dedução específica (2 × 8,54 IAS)"
            } else {
                "Dedução específica (8,54 IAS)"
            },
            valor = resultado.deducaoEspecifica
        )
        LinhaSeNaoZero("Rendimento coletável", resultado.rendimentoColetavel)
        LinhaSeNaoZero(
            rotulo = "Abatimento por mínimo de existência (art. 70.º)",
            valor = resultado.abatimentoMinimoExistencia,
            formata = ::abatimentoFormatado
        )
        LinhaSeNaoZero("Coletável após abatimento", resultado.coletavelAposAbatimento)
        LinhaSeNaoZero(
            rotulo = estado.percentagemIrsJovem?.let { "Isenção IRS Jovem ($it %)" }
                ?: "Isenção IRS Jovem",
            valor = resultado.isencaoIrsJovem
        )
        LinhaSeNaoZero("Coletável após IRS Jovem", resultado.coletavelAposJovem)

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        LinhaSeNaoZero("IRS devido", resultado.coletaDevida, destaque = true)

        // O quociente não é imposto a mais: é a forma de o calcular. Aqui vê-se quanto a mesma soma
        // pagaria tratada como um só titular (uma só dedução específica).
        if (estado.tributacaoConjunta) {
            LinhaSeNaoZero("Sem quociente conjugal seria", estado.coletaSeIndividual)
        }

        LinhaSeNaoZero("Retenções efetuadas no ano", resultado.retencoesEfetuadas)
        LinhaSeNaoZero("Deduções à coleta", resultado.deducoesColetaAplicadas)

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // O fecho das contas: quanto sai (a pagar) ou quanto volta (a receber).
        LinhaSeNaoZero(
            rotulo = if (aPagar) {
                "A PAGAR quando entregares o IRS"
            } else {
                "A RECEBER quando entregares o IRS"
            },
            valor = resultado.diferenca,
            destaque = true,
            corValor = cor,
            formata = ::diferencaFormatada
        )

        // Fecho do modo conjunto: quanto se poupa face a tributar o agregado como um só.
        if (estado.tributacaoConjunta) {
            Text(
                text = "O quociente conjugal poupa-te " +
                    "${estado.poupancaQuociente.milParaEuros()} face à tributação " +
                    "individual do agregado.",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        // Bruto que não chega à dedução específica: coletável a 0 e nada a pagar de IRS.
        if (resultado.rendimentoBruto > 0L && resultado.rendimentoColetavel == 0L) {
            Text(
                text = "O rendimento bruto não cobre a dedução específica: o coletável fica 0 " +
                    "e o IRS devido também. É o esperado — um ano com pouco rendimento não " +
                    "paga IRS.",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Quem é o contribuinte e de onde vêm as regras — no fim, não no topo.
 *
 * A situação familiar e a região não se editam aqui: vêm do Contrato e é lá que se mudam. Por isso
 * o resumo é uma linha de leitura com o atalho «Editar» ao lado, e não três campos desativados. O
 * IRS Jovem só aparece quando se aplica.
 */
@Composable
private fun ResumoDoContribuinte(estado: SimuladorUiState, onEditarContrato: () -> Unit) {
    val cinza = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = resumoFamiliar(estado),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${rotuloRegiao(estado.regiao)} · vem do Contrato",
                style = MaterialTheme.typography.bodySmall,
                color = cinza
            )
            estado.percentagemIrsJovem?.let { percentagem ->
                Text(
                    text = "IRS Jovem: isenção de $percentagem %",
                    style = MaterialTheme.typography.bodySmall,
                    color = cinza
                )
            }
        }
        TextButton(
            onClick = onEditarContrato,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("simulador-editar-contrato")
        ) {
            Text("Editar")
        }
    }
}

/**
 * Uma linha das contas que só existe quando tem valor.
 *
 * A regra do ecrã é não mostrar 0,00 €: um abatimento que não houve, um IRS Jovem que não se aplica
 * e umas retenções a zero não dizem nada. [formata] permite os dois formatos que não são o simples
 * "x €": o abatimento (que sai ao rendimento, com o sinal) e a diferença (com o sinal explícito de
 * quem paga a quem).
 */
@Composable
private fun LinhaSeNaoZero(
    rotulo: String,
    valor: Long,
    destaque: Boolean = false,
    corValor: Color? = null,
    formata: (Long) -> String = { it.milParaEuros() }
) {
    if (valor == 0L) return
    LinhaCalculo(
        rotulo = rotulo,
        valor = formata(valor),
        destaque = destaque,
        corValor = corValor
    )
}

/**
 * De onde veio o valor do campo: com recibos guardados, diz em quantos meses se apoia e quais;
 * sem nenhum, avisa que está no valor base do CCT. Quando foi escrito à mão, aparece o aviso e
 * o «Repor», que devolve o pré-preenchido.
 */
@Composable
private fun OrigemDoRendimento(estado: SimuladorUiState, onRepor: () -> Unit) {
    val cinza = MaterialTheme.colorScheme.onSurfaceVariant
    val estilo = MaterialTheme.typography.bodySmall

    if (estado.mesesRegistados > 0) {
        val meses = if (estado.mesesRegistados == 1) "1 mês" else "${estado.mesesRegistados} meses"
        Text(
            text = "Baseado em $meses " +
                "(${estado.mesesRegistadosRotulos.joinToString(", ")}): " +
                estado.rendimentoAcumuladoMil.milParaEuros(),
            style = estilo,
            color = cinza
        )
        Text(
            text = "Projeção: média mensal × 12",
            style = estilo,
            color = cinza
        )
    } else {
        Text(
            text = "Ainda não tens recibos guardados neste ano.",
            style = estilo,
            color = cinza
        )
        if (!estado.valorEditadoManualmente) {
            Text(
                text = "Estás a simular com o valor base do CCT (${estado.rendimentoAnualTexto} €).",
                style = estilo,
                color = cinza
            )
        }
        Text(
            text = "Edita se quiseres simular outro cenário.",
            style = estilo,
            color = cinza
        )
    }

    if (estado.valorEditadoManualmente) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (estado.mesesRegistados > 0) {
                    "Valor editado manualmente. Toca em «Repor» para voltar aos valores " +
                        "registados."
                } else {
                    "Valor editado manualmente. Toca em «Repor» para voltar ao valor base do CCT."
                },
                modifier = Modifier.weight(1f),
                style = estilo,
                color = cinza
            )
            TextButton(onClick = onRepor) {
                Text("Repor")
            }
        }
    }
}

@Composable
private fun Rotulo(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold
    )
}

/** "Casado(a) · 2 titulares · 2 dependentes": a linha de resumo do fim do ecrã. */
private fun resumoFamiliar(estado: SimuladorUiState): String {
    val titulares = if (estado.titulares == 1) "1 titular" else "${estado.titulares} titulares"
    val dependentes = when (estado.numeroDependentes) {
        0 -> "0 dependentes"
        1 -> "1 dependente"
        else -> "${estado.numeroDependentes} dependentes"
    }
    return "${rotuloEstadoCivil(estado.estadoCivil)} · $titulares · $dependentes"
}

/** Rótulo do estado civil como no Contrato: o nome da enum não se mostra a ninguém. */
private fun rotuloEstadoCivil(estadoCivil: String): String = when (estadoCivil) {
    "SOLTEIRO" -> "Solteiro(a)"
    "CASADO" -> "Casado(a)"
    "VIUVO" -> "Viúvo(a)"
    "DIVORCIADO" -> "Divorciado(a)"
    else -> estadoCivil
}

/** Rótulo da região como no Contrato: o nome da enum não se mostra a ninguém. */
private fun rotuloRegiao(regiao: String): String = when (regiao) {
    "CONTINENTE" -> "Continente"
    "ACORES" -> "Açores"
    "MADEIRA" -> "Madeira"
    else -> regiao
}

/**
 * O abatimento só aparece quando há o que abater: 0,00 € é uma linha que não diz nada e que o
 * ecrã esconde, como todas as outras ([LinhaSeNaoZero]). Positivo leva o sinal, porque sai ao
 * rendimento coletável.
 */
private fun abatimentoFormatado(abatimento: Long): String =
    if (abatimento <= 0L) 0L.milParaEuros() else "\u2212" + abatimento.milParaEuros()

/**
 * O valor do cartão sai sem sinal: a palavra ao lado (A PAGAR / A RECEBER) já diz de que lado cai, e
 * um "+" ou um "−" era a mesma informação dita duas vezes. Na tabela das contas o sinal mantém-se
 * ([diferencaFormatada]), porque lá não há palavra nenhuma a explicar o sentido.
 */
private fun diferencaAbsolutaFormatada(diferenca: Long): String =
    (if (diferenca < 0L) -diferenca else diferenca).milParaEuros()

/** "+688,00 €" / "−7 520,73 €": com o sinal explícito não há dúvida de quem paga a quem. */
private fun diferencaFormatada(diferenca: Long): String {
    val texto = diferenca.milParaEuros()
    return when {
        diferenca > 0L -> "+$texto"
        diferenca < 0L -> texto.replaceFirst("-", "\u2212")
        else -> texto
    }
}

/**
 * Linha da tabela de contas: rótulo à esquerda, valor à direita.
 *
 * O `weight(1f)` no rótulo é o que evita a colisão com o valor: o rótulo cede espaço e pode
 * quebrar em duas linhas (reticências à terceira); o valor nunca quebra — sai sempre inteiro,
 * numa linha só, com 16 dp de respiro entre os dois.
 *
 * @param destaque valor a negrito (o IRS devido e o fecho das contas)
 * @param corValor cor do valor; por omissão, a cor normal do texto
 */
@Composable
private fun LinhaCalculo(
    rotulo: String,
    valor: String,
    destaque: Boolean = false,
    corValor: Color? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = rotulo,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = valor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (destaque) FontWeight.Bold else FontWeight.Medium,
            color = corValor ?: MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false
        )
    }
}
