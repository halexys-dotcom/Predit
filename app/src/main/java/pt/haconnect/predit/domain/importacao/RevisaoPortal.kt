package pt.haconnect.predit.domain.importacao

import pt.haconnect.predit.domain.calc.DiaProjetado
import pt.haconnect.predit.domain.calc.ORIGEM_PDF
import pt.haconnect.predit.domain.calc.duracaoMinutos
import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.calc.tipoDerivadoDoPdf
import pt.haconnect.predit.domain.calc.veioDoPdf
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno
import java.time.LocalDate
import java.time.YearMonth

/**
 * O que um código do portal (`FFERIAS`) passa a ser na app.
 *
 * O utilizador escolhe-o no ecrã de revisão (ver [DiaRevisao.escolha]) e a escolha fica guardada —
 * na importação seguinte o código já entra sozinho.
 */
sealed interface DestinoCodigo {

    /** Um tipo do catálogo: uma ausência (Férias, Baixa, ...) ou a Folga. */
    data class Tipo(val tipoTurnoId: Long) : DestinoCodigo

    /** O dia existe na página mas não é trabalho nem ausência registada: não entra na escala. */
    data object Ignorar : DestinoCodigo
}

/** O que fica escrito no DataStore para [DestinoCodigo.Ignorar]. */
const val TEXTO_IGNORAR = "IGNORAR"

/**
 * A forma de guardar um destino: o id do tipo, ou [TEXTO_IGNORAR].
 *
 * Guarda-se o id e não o nome do tipo: o nome é do utilizador e muda quando ele quiser; o id é a
 * ligação à linha do catálogo que a ausência vai apontar.
 */
fun DestinoCodigo.paraTexto(): String = when (this) {
    DestinoCodigo.Ignorar -> TEXTO_IGNORAR
    is DestinoCodigo.Tipo -> tipoTurnoId.toString()
}

/** O inverso de [paraTexto]; null quando o valor guardado não é um destino válido. */
fun destinoDoTexto(texto: String?): DestinoCodigo? = when {
    texto == null -> null
    texto == TEXTO_IGNORAR -> DestinoCodigo.Ignorar
    else -> texto.toLongOrNull()?.takeIf { it > 0L }?.let { DestinoCodigo.Tipo(it) }
}

/**
 * O que a escala já previa para um dia — o outro lado do ecrã de revisão.
 *
 * O portal diz uma coisa; a app já tem outra (o dia importado antes, a folga do PDF, o turno da
 * rotação). As duas aparecem lado a lado e o dia é destacado quando não coincidem: é essa
 * diferença que mostra ao utilizador que a empresa mexeu na escala.
 */
data class PrevisaoDoDia(
    /** Por palavras: `Turno 13:00–21:00`, `Folga`, `Férias` ou `Sem escala`. */
    val descricao: String,
    val inicioMin: Int? = null,
    val fimMin: Int? = null,
    val ehFolga: Boolean = false,
    /** Havia alguma coisa prevista para o dia (mesmo que não sejam horas: uma ausência). */
    val temEscala: Boolean = false
)

/** O dia não tinha nada: nem dia importado, nem folga, nem projeção. */
val SEM_ESCALA = PrevisaoDoDia("Sem escala")

/**
 * O que a escala previa no dia, para o ecrã de revisão.
 *
 * A ordem é a da app: um dia que veio do PDF manda (as horas **previstas**, não as que o utilizador
 * registou depois); sem ele, vale a projeção — a rotação em vigor, com as horas do tipo do
 * catálogo.
 *
 * @param diaReal o registo que já existe naquele dia, se existir.
 * @param projetado o dia na projeção da escala
 *   ([pt.haconnect.predit.domain.calc.diasProjetadosPara]).
 */
fun previsaoDoDia(
    diaReal: DiaReal?,
    projetado: DiaProjetado?,
    tipos: List<TipoTurno>
): PrevisaoDoDia {
    if (diaReal != null && diaReal.veioDoPdf()) {
        val inicio = diaReal.previstoInicioMin ?: diaReal.inicioMin
        val fim = diaReal.previstoFimMin ?: diaReal.fimMin
        val pausa = diaReal.previstoPausaMin ?: diaReal.pausaMin
        val tipo = diaReal.tipoTurnoId?.let { id -> tipos.firstOrNull { it.id == id } }
            ?: tipoDerivadoDoPdf(inicio, fim, pausa, tipos)
        return if (tipo?.categoria == CategoriaTurno.FOLGA ||
            duracaoMinutos(inicio, fim, pausa) <= 0
        ) {
            PrevisaoDoDia("Folga", ehFolga = true, temEscala = true)
        } else {
            previsaoDoTurno(inicio, fim)
        }
    }

    // Sem dia guardado, a projeção só traz o tipo: as horas são as do tipo do catálogo.
    val tipo = projetado?.tipoTurnoId
        ?.let { id -> tipos.firstOrNull { it.id == id } }
        ?: return SEM_ESCALA

    return when (tipo.categoria) {
        CategoriaTurno.FOLGA -> PrevisaoDoDia("Folga", ehFolga = true, temEscala = true)
        CategoriaTurno.TRABALHO -> previsaoDoTurno(tipo.inicioMin, tipo.fimMin)
        // Férias, baixa ou feriado projetado: não são horas, mas são escala — e um turno no portal
        // onde a app tinha uma ausência é uma diferença que tem de ficar à vista.
        else -> PrevisaoDoDia(tipo.nome, temEscala = true)
    }
}

private fun previsaoDoTurno(inicioMin: Int, fimMin: Int) = PrevisaoDoDia(
    descricao = "Turno ${formatarHoraMin(inicioMin)}–${formatarHoraMin(fimMin)}",
    inicioMin = inicioMin,
    fimMin = fimMin,
    temEscala = true
)

/**
 * O portal diz o mesmo que a escala previa?
 *
 * Só os turnos se comparam ao minuto. Uma folga prevista contra um código (`FFERIAS`) não é uma
 * diferença: em ambos os casos não se trabalha. Um código contra um turno previsto é: a empresa
 * trocou um dia de trabalho por uma ausência (ou o contrário).
 */
fun portalDiferenteDaPrevisao(dia: DiaPortal, previsao: PrevisaoDoDia): Boolean = when (dia.tipo) {
    TipoDiaPortal.TURNO -> !previsao.temEscala || previsao.ehFolga ||
        previsao.inicioMin != dia.inicioMin || previsao.fimMin != dia.fimMin

    TipoDiaPortal.FOLGA -> previsao.temEscala && !previsao.ehFolga

    TipoDiaPortal.CODIGO -> previsao.temEscala && !previsao.ehFolga

    // Um dia com horas mas sem hora de início nem de fim: não há horas para comparar, mas se a
    // escala não previa trabalho nenhum o dia é uma diferença que fica à vista.
    TipoDiaPortal.SEM_HORARIO -> !previsao.temEscala || previsao.ehFolga

    // Um dia que a empresa ainda não publicou não se compara com nada.
    TipoDiaPortal.NAO_PUBLICADO -> false
}

/** O que a página diz de um dia, por palavras: `Turno 13:00–21:00 · P1 ES`. */
fun ditoDoPortal(dia: DiaPortal): String = when (dia.tipo) {
    TipoDiaPortal.TURNO -> buildString {
        append("Turno ")
        append(formatarHoraMin(dia.inicioMin ?: 0))
        append("–")
        append(formatarHoraMin(dia.fimMin ?: 0))
        if (dia.postos.isNotEmpty()) {
            append(" · ")
            append(dia.postos.joinToString(" + "))
        }
    }

    TipoDiaPortal.FOLGA -> "Folga"
    TipoDiaPortal.NAO_PUBLICADO -> "Não publicado"
    // Um dia que o ficheiro não identifica: o código interno (`DESCONHECIDO`) não dizia nada a
    // ninguém — o que se sabe do dia é a duração que o ficheiro trouxe.
    TipoDiaPortal.CODIGO -> when (val texto = dia.codigo) {
        null -> "Código sem texto"
        CODIGO_SEM_HORARIO -> "Sem horário" +
            (dia.duracaoMin ?: dia.horasDiaMin).takeIf { it > 0 }
                ?.let { " · ${formatarHoraMin(it)}" }.orEmpty()

        else -> texto
    }

    // Só a duração e a tarefa: o que se sabe do dia é a duração, o posto e que falta o horário.
    TipoDiaPortal.SEM_HORARIO -> buildString {
        append("Sem horário")
        (dia.duracaoMin ?: dia.horasDiaMin).takeIf { it > 0 }
            ?.let { append(" · ${formatarHoraMin(it)}") }
        if (dia.postos.isNotEmpty()) {
            append(" · ")
            append(dia.postos.joinToString(" + "))
        }
    }
}

/** Um dia do ecrã de revisão: o que o portal diz, o que já estava previsto, e o que se faz dele. */
data class DiaRevisao(
    val dia: DiaPortal,
    /** O que a página diz, por palavras ([ditoDoPortal]). */
    val ditoPortal: String,
    val previsao: PrevisaoDoDia,
    /** O portal e a escala prevista não coincidem (o dia fica destacado). */
    val diferenca: Boolean,
    /** Entra na importação? O utilizador pode marcar e desmarcar cada dia. */
    val incluido: Boolean,
    /** O destino do código, quando o dia é um [TipoDiaPortal.CODIGO]. */
    val escolha: DestinoCodigo? = null,
    /** O dia já tem um registo do utilizador: é preciso perguntar antes de o substituir. */
    val temRegistoManual: Boolean = false
) {
    val epochDay: Long get() = dia.data.toEpochDay()
}

/**
 * O dia entra na importação por omissão?
 *
 * - Dias passados: não. Existem na página (a empresa mostra o mês inteiro) mas já estão vividos; se
 *   o utilizador os quiser, marca-os à mão.
 * - `Not available`: nunca.
 * - Código sem correspondência: não — enquanto o utilizador não disser o que é, o dia fica
 *   desmarcado. É assim que nenhuma ausência entra na app por adivinhação.
 */
fun entraPorOmissao(dia: DiaPortal, escolha: DestinoCodigo?, hoje: Long): Boolean {
    if (dia.data.toEpochDay() < hoje) return false
    return when (dia.tipo) {
        TipoDiaPortal.TURNO, TipoDiaPortal.FOLGA -> true
        TipoDiaPortal.CODIGO -> escolha != null && escolha != DestinoCodigo.Ignorar
        // Sem hora de início e de fim não se grava um turno: o dia pede que o utilizador o registe.
        TipoDiaPortal.SEM_HORARIO, TipoDiaPortal.NAO_PUBLICADO -> false
    }
}

/**
 * As linhas do ecrã de revisão.
 *
 * `Not available` desaparece da lista: o dia ainda não tem escala e importá-lo seria gravar um dia
 * sem horas como se fosse folga. Todos os outros entram — incluindo os dias passados, que vêm
 * desmarcados ([entraPorOmissao]).
 *
 * @param previsoes o que a escala previa, por epochDay (ver [previsaoDoDia]).
 * @param registos os registos que já existem, por epochDay — para saber quais são do utilizador.
 * @param codigos as correspondências já guardadas (`FFERIAS` → tipo).
 * @param hoje o epochDay de hoje: é a fronteira do que vem marcado.
 */
fun revisaoDoPortal(
    leitura: LeituraPortal,
    previsoes: Map<Long, PrevisaoDoDia>,
    registos: Map<Long, DiaReal>,
    codigos: Map<String, DestinoCodigo>,
    hoje: Long
): List<DiaRevisao> = leitura.dias
    .filter { it.tipo != TipoDiaPortal.NAO_PUBLICADO }
    .map { dia ->
        val epochDay = dia.data.toEpochDay()
        val previsao = previsoes[epochDay] ?: SEM_ESCALA
        val escolha = dia.codigo?.let { codigos[it] }
        val registo = registos[epochDay]
        DiaRevisao(
            dia = dia,
            ditoPortal = ditoDoPortal(dia),
            previsao = previsao,
            diferenca = portalDiferenteDaPrevisao(dia, previsao),
            incluido = entraPorOmissao(dia, escolha, hoje),
            escolha = escolha,
            temRegistoManual = registo != null && registo.origem != ORIGEM_PDF
        )
    }
    .sortedBy { it.dia.data }

/**
 * O tipo do catálogo que dá a cor ao cartão do dia no ecrã de revisão.
 *
 * O cartão é pintado com a cor do tipo ([TipoTurno.cor]) — a mesma cor que o calendário vai mostrar
 * depois de importar — e não com uma cor inventada para este ecrã:
 * - um turno usa o tipo de trabalho com as mesmas horas (e, sem nenhum, o primeiro de trabalho, que
 *   é o que o chip do dia deriva depois da importação);
 * - uma folga usa o tipo de folga do catálogo;
 * - um código usa o tipo escolhido no seletor — é isto que faz o cartão mudar de cor no momento em
 *   que o utilizador responde.
 *
 * Null quando não há tipo a pintar: um código ainda por mapear (o cartão fica com o aviso), um
 * código mapeado para ignorar, ou um catálogo sem o tipo em causa (o cartão fica neutro).
 */
fun tipoDoDiaDeRevisao(linha: DiaRevisao, tipos: List<TipoTurno>): TipoTurno? =
    when (linha.dia.tipo) {
        TipoDiaPortal.TURNO -> tipoDerivadoDoPdf(
            linha.dia.inicioMin ?: 0,
            linha.dia.fimMin ?: 0,
            0,
            tipos
        )

        TipoDiaPortal.FOLGA -> tipos.firstOrNull { it.categoria == CategoriaTurno.FOLGA }

        TipoDiaPortal.CODIGO -> (linha.escolha as? DestinoCodigo.Tipo)
            ?.let { escolha -> tipos.firstOrNull { it.id == escolha.tipoTurnoId } }

        // Sem horas não há tipo de turno a derivar, e sem código não há tipo escolhido: o cartão fica
        // neutro e é o aviso que pede a resposta ao utilizador.
        TipoDiaPortal.SEM_HORARIO, TipoDiaPortal.NAO_PUBLICADO -> null
    }

/**
 * Um dia do portal no modelo que o importador do PDF já usa ([DiaImportado]).
 *
 * - TURNO → as horas do portal. A pausa é o que sobra entre o horário e a duração que o portal
 *   conta (`09:00-18:00 (08:00)` tem uma hora de pausa); assim as horas do dia são as que a
 *   empresa diz, e não as que resultam do horário.
 * - FOLGA → um dia de zero horas (é o que a app mostra como folga).
 * - CÓDIGO com um tipo de categoria FOLGA → o mesmo dia de zero horas.
 * - CÓDIGO com uma ausência → zero horas com [DiaImportado.tipoAusenciaId]: quem grava o dia é a
 *   tabela das ausências, para a falta contar no recibo (férias e baixa não são folgas).
 * - Sem correspondência, ou `Not available` → null: o dia não entra.
 */
fun diaImportadoDe(
    dia: DiaPortal,
    escolha: DestinoCodigo?,
    tipos: List<TipoTurno>
): DiaImportado? = when (dia.tipo) {
    TipoDiaPortal.TURNO -> {
        val inicio = dia.inicioMin
        val fim = dia.fimMin
        if (inicio == null || fim == null) {
            null
        } else {
            val bruto = duracaoMinutos(inicio, fim, 0)
            val duracao = dia.duracaoMin ?: bruto
            DiaImportado(
                epochDay = dia.data.toEpochDay(),
                inicioMin = inicio,
                fimMin = fim,
                pausaMin = (bruto - duracao).coerceAtLeast(0),
                duracaoMin = duracao,
                posto = dia.postos.joinToString(" + ").ifBlank { null }
            )
        }
    }

    TipoDiaPortal.FOLGA -> diaSemHoras(dia)

    TipoDiaPortal.CODIGO -> when (escolha) {
        is DestinoCodigo.Tipo -> {
            val tipo = tipos.firstOrNull { it.id == escolha.tipoTurnoId }
            when {
                tipo == null -> null
                tipo.categoria == CategoriaTurno.FOLGA -> diaSemHoras(dia)
                else -> diaSemHoras(dia).copy(tipoAusenciaId = tipo.id)
            }
        }

        else -> null
    }

    // Um dia com duração mas sem hora de início e de fim não tem como ser um turno: nunca é gravado
    // sozinho — o utilizador vê-o desmarcado na revisão e regista-o à mão.
    TipoDiaPortal.SEM_HORARIO, TipoDiaPortal.NAO_PUBLICADO -> null
}

private fun diaSemHoras(dia: DiaPortal) = DiaImportado(
    epochDay = dia.data.toEpochDay(),
    inicioMin = 0,
    fimMin = 0,
    pausaMin = 0,
    duracaoMin = 0
)

/**
 * O plano que o botão "Importar N dias" vai gravar, no modelo do importador do PDF
 * ([PlanoImportado]) — a revisão e o PDF passam a ter o mesmo caminho de escrita.
 *
 * A data de referência é o mês com mais dias marcados: uma página de dezembro abre com os últimos
 * dias de novembro, e é dezembro que manda nos totais do mês (empatados, fica o mais antigo).
 */
fun planoDaRevisao(
    dias: List<DiaRevisao>,
    tipos: List<TipoTurno>,
    avisos: List<String> = emptyList()
): PlanoImportado {
    val importados = dias
        .filter { it.incluido }
        .mapNotNull { diaImportadoDe(it.dia, it.escolha, tipos) }
        .sortedBy { it.epochDay }

    val mesReferencia = importados
        .groupBy { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) }
        .maxByOrNull { it.value.size }
        ?.key

    return PlanoImportado(
        contratoTrabalhoMin = null,
        mesReferencia = mesReferencia,
        dias = importados,
        totalMinutos = importados.sumOf { it.duracaoMin },
        avisos = avisos
    )
}
