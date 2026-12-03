package pt.haconnect.predit.domain.importacao

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import pt.haconnect.predit.domain.calc.normalizarPosto
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** O que a linha de turnos diz de um dia da tabela do portal. */
enum class TipoDiaPortal {
    /** Um turno: `HH:MM-HH:MM (HH:MM)` no texto e os postos nos `<span>`. */
    TURNO,

    /** Folga: a célula tem a classe `jouroff` ou o texto `OFF`. */
    FOLGA,

    /** `Not available`: a escala daquele dia ainda não foi publicada. */
    NAO_PUBLICADO,

    /** Outro código, que o utilizador associa a um tipo (`FFERIAS`, ...). */
    CODIGO,

    /**
     * Um dia com horas e um posto, mas sem hora de início e de fim.
     *
     * O PDF do Planete Pocket escreve a duração (`08:00`) e a tarefa (`LIS FigoM - ES`) e deixa as
     * colunas `Début`/`Fin` vazias. O dia não se adivinha nem se perde: entra na revisão desmarcado,
     * para o utilizador o registar à mão (ver [entraPorOmissao]).
     */
    SEM_HORARIO
}

/**
 * O código que fica no lugar de um dia que o ficheiro não identifica.
 *
 * O PDF do Planete Pocket traz a duração do dia mas nem sempre traz o horário (`Début`/`Fin`) nem o
 * `Code absence`: a página do portal diz `FFERIAS` e o PDF sai só com `08:00`. O dia não se pode
 * perder — entra na revisão com este código, para o utilizador dizer o que é.
 *
 * Não é um código do portal e nunca se guarda a correspondência dele: o dia seguinte sem horário pode
 * ser outra coisa (o 30/11 é Férias, o 15 pode ser Baixa), por isso a pergunta faz-se dia a dia.
 */
const val CODIGO_SEM_HORARIO = "DESCONHECIDO"

/**
 * O estado do dia tal como o portal o pinta.
 *
 * `date_rouge` é um dia passado, `date_vert` é hoje e `date_bleu` é futuro. É informação guardada
 * para o ecrã; não muda nada na leitura.
 */
enum class EstadoDia { PASSADO, HOJE, FUTURO, DESCONHECIDO }

/**
 * Um dia da tabela da escala do portal.
 *
 * As horas ficam em minutos desde a meia-noite (o que o resto da app usa) e não em `LocalTime`:
 * um turno que acaba depois da meia-noite compara-se em minutos (`floorMod(fim - inicio, 1440)`) e
 * não se confunde com o dia seguinte.
 */
data class DiaPortal(
    val data: LocalDate,
    /** As horas do dia, as que o portal conta em `02/11/2026 (08:00)`. */
    val horasDiaMin: Int,
    val tipo: TipoDiaPortal,
    val inicioMin: Int? = null,
    val fimMin: Int? = null,
    val duracaoMin: Int? = null,
    /** Os postos do dia, pela ordem do portal e sem repetidos. */
    val postos: List<String> = emptyList(),
    /**
     * O texto do posto tal como o ficheiro o escreveu (`LIS StaffCrPr - ES, LIS FigoM - ES`), antes
     * de [postos] o limpar. É o que a revisão mostra quando o dia não tem horas (SEM_HORARIO) e o que
     * confirma que o dia foi lido como está no PDF.
     */
    val postoOriginal: String? = null,
    /** O texto do dia quando é um [TipoDiaPortal.CODIGO] (`FFERIAS`). */
    val codigo: String? = null,
    val estado: EstadoDia = EstadoDia.DESCONHECIDO,
    /** A cor da célula (`#960000`), guardada como informação. */
    val cor: String? = null,
    /** O que não bate: a duração do turno não coincide com o horário. */
    val aviso: String? = null
)

/**
 * O que a página do portal deu: os dias que se leram, e as semanas que ficaram de fora.
 *
 * Os avisos não são dias: são anomalias da página (uma semana com um número de células diferente do
 * número de datas). Os dias que não se conseguiram ler não aparecem — quem importa fica a saber
 * pelo aviso, em vez de lhe aparecer um dia a zeros.
 */
data class LeituraPortal(
    val dias: List<DiaPortal>,
    val avisos: List<String> = emptyList()
)

/** `02/11/2026 (00:00)`: a célula de datas, com as horas que o portal conta nesse dia. */
private val DATA_NO_PORTAL = Regex("""^(\d{2})/(\d{2})/(\d{4})\s*\(\s*(\d{2}):(\d{2})\s*\)$""")

/**
 * O horário de um turno, em qualquer ponto do texto da célula: `13:00-21:00`.
 *
 * Não está preso às pontas da célula de propósito. A página do portal tanto escreve
 * `13:00-21:00 (08:00)` como repete o horário depois da duração,
 * `13:00-21:00 (08:00) (13:00-21:00)`: a versão presa às pontas lia a segunda forma como um código
 * de ausência, o ecrã de importação perguntava o que era o dia e a importação ficava à espera de
 * uma resposta para um turno que estava lá.
 *
 * Procura-se no texto já sem parênteses: o que o portal põe entre eles é a duração (e a repetição
 * do turno), não o horário.
 */
private val HORARIO_DO_TURNO = Regex("""(\d{1,2}):(\d{2})\s*[-–]\s*(\d{1,2}):(\d{2})""")

/**
 * `(08:00)`: a duração que o portal conta do turno, entre parênteses.
 *
 * É a duração oficial — a que a empresa paga — e pode não ser igual ao tempo entre a entrada e a
 * saída. Quando as duas não batem, o dia leva o aviso "a duração não bate com o horário" em vez de
 * uma das duas ser escolhida em silêncio.
 */
private val DURACAO_ENTRE_PARENTESES = Regex("""\(\s*(\d{1,2}):(\d{2})\s*\)""")

/** Tudo o que está entre parênteses (`(08:00)`, `(13:00-21:00)`), para o horário ser procurado no resto. */
private val TEXTO_ENTRE_PARENTESES = Regex("""\([^)]*\)""")

/** A cor com que o portal pinta a célula: `style="background-color:#960000;"`. */
private val COR_DA_CELULA = Regex("""(?i)background-color:\s*(#[0-9a-f]{6})""")

private const val MINUTOS_POR_DIA = 1440

private val DIA_E_MES = DateTimeFormatter.ofPattern("dd/MM")

/**
 * Lê a escala da página `mon-planning` do portal ICTS.
 *
 * A página é uma tabela de duas linhas por semana: a das datas (`td.jour`, `02/11/2026 (00:00)`) e,
 * logo abaixo, a dos turnos (`td.heure`). Lê-se por pares — a data da célula de cima dá o dia e as
 * horas do dia, a célula de baixo dá o turno. Uma semana cujas duas linhas não tenham o mesmo número
 * de células fica de fora com um aviso: é preferível perder uma semana a juntar o turno de um dia
 * ao dia seguinte.
 *
 * @throws IllegalArgumentException com "o formato do portal mudou" quando a página tem tabela mas
 *   nenhuma linha de datas, e com "não encontrei a página da escala" quando não tem tabela nenhuma.
 *   Nunca devolve zero dias em silêncio: uma lista vazia parece um mês sem turnos.
 */
fun lerPortalIcts(html: String): LeituraPortal {
    val documento = Jsoup.parse(html, "")
    val linhas = documento.select("tr")
    val dias = mutableListOf<DiaPortal>()
    val avisos = mutableListOf<String>()

    for (indice in linhas.indices) {
        val celulas = linhas[indice].celulas()
        if (celulas.isEmpty()) continue
        // A linha das datas: todas as células são `td.jour`, e a primeira é uma data.
        if (!celulas.all { it.hasClass("jour") }) continue
        val primeira = dataDaCelula(celulas.first()) ?: continue

        val datas = celulas.mapNotNull { dataDaCelula(it) }
        val turnos = linhas.getOrNull(indice + 1)?.celulas()
            ?.filter { it.hasClass("heure") }
            .orEmpty()
        if (datas.size != turnos.size) {
            avisos.add(
                "semana de ${primeira.data.format(DIA_E_MES)}: " +
                    "${datas.size} datas mas ${turnos.size} células"
            )
            continue
        }

        datas.zip(turnos).forEach { (data, celula) -> dias.add(diaDe(data, celula)) }
    }

    if (dias.isEmpty()) {
        val mensagem = if (documento.select("table").isNotEmpty()) {
            "o formato do portal mudou"
        } else {
            "não encontrei a página da escala"
        }
        throw IllegalArgumentException(mensagem)
    }

    return LeituraPortal(dias, avisos)
}

/** A data e as horas do dia, lidas da célula `td.jour`. */
private data class DataDoPortal(val data: LocalDate, val horasDiaMin: Int)

/** Uma célula `td.jour` (`02/11/2026 (00:00)`) como data, ou null se não for uma data. */
private fun dataDaCelula(celula: Element): DataDoPortal? {
    val encontrado = DATA_NO_PORTAL.find(textoDaCelula(celula)) ?: return null
    val valores = encontrado.groupValues
    val data = try {
        LocalDate.of(valores[3].toInt(), valores[2].toInt(), valores[1].toInt())
    } catch (_: Exception) {
        // Uma data que não existe (`31/02/2027`) não é uma data: o par desta semana fica de fora e
        // o número de células deixa de bater, o que dá um aviso em vez de um dia inventado.
        return null
    }
    return DataDoPortal(data, valores[4].toInt() * 60 + valores[5].toInt())
}

/** O dia: a data da célula de cima e o que a célula de baixo diz. */
private fun diaDe(data: DataDoPortal, celula: Element): DiaPortal {
    val texto = textoDaCelula(celula)
    val base = DiaPortal(
        data = data.data,
        horasDiaMin = data.horasDiaMin,
        tipo = TipoDiaPortal.CODIGO,
        estado = estadoDaCelula(celula),
        cor = COR_DA_CELULA.find(celula.attr("style"))?.groupValues?.get(1)
    )
    // O horário procura-se fora dos parênteses: é lá que o portal põe a duração e, em algumas
    // células, o turno outra vez (`13:00-21:00 (08:00) (13:00-21:00)`).
    val horario = HORARIO_DO_TURNO.find(texto.replace(TEXTO_ENTRE_PARENTESES, " "))
    // A duração que o portal conta do turno, quando a escreve: o `(08:00)`.
    val duracaoDoPortal = DURACAO_ENTRE_PARENTESES.find(texto)?.let { encontrado ->
        encontrado.groupValues[1].toInt() * 60 + encontrado.groupValues[2].toInt()
    }

    return when {
        // A classe manda, e o texto é a confirmação: um `OFF` sem `jouroff` também é folga.
        celula.hasClass("jouroff") || texto.equals("OFF", ignoreCase = true) ->
            base.copy(tipo = TipoDiaPortal.FOLGA)

        // Basta o horário para o dia ser um turno: o resto do texto da célula (a duração entre
        // parênteses, o turno repetido) não muda o que o dia é.
        horario != null -> {
            val (hInicio, mInicio, hFim, mFim) = horario.destructured
            val inicio = hInicio.toInt() * 60 + mInicio.toInt()
            val fim = hFim.toInt() * 60 + mFim.toInt()
            // O turno que passa a meia-noite conta a partir das 24:00 e não dá a volta ao dia.
            val decorrido = Math.floorMod(fim - inicio, MINUTOS_POR_DIA)
            // Sem o `(08:00)` na célula, a duração é o tempo entre a entrada e a saída.
            val duracao = duracaoDoPortal ?: decorrido
            base.copy(
                tipo = TipoDiaPortal.TURNO,
                inicioMin = inicio,
                fimMin = fim,
                duracaoMin = duracao,
                postos = postosDaCelula(celula),
                aviso = if (decorrido != duracao) "a duração não bate com o horário" else null
            )
        }

        texto.equals("Not available", ignoreCase = true) ->
            base.copy(tipo = TipoDiaPortal.NAO_PUBLICADO)

        // Tudo o resto é um código que o utilizador conhece (`FFERIAS`, `FEST`, ...): fica como
        // [TipoDiaPortal.CODIGO] e é o ecrã de importação que deixa associá-lo a um tipo.
        else -> base.copy(codigo = texto)
    }
}

/**
 * O texto da célula, sem os postos.
 *
 * Os postos vivem em `<span>` dentro do turno (`13:00-21:00 (08:00)` e depois `CC ES`): se ficassem
 * no texto, o turno não casava com [HORARIO_DO_TURNO]. Os espaços são colados porque o HTML guardado
 * pelo Chrome parte o texto em duas linhas (`13:00-21:00 (` + `08:00)`).
 */
private fun textoDaCelula(celula: Element): String {
    val semPostos = celula.clone()
    semPostos.select("span").remove()
    return semPostos.text().replace(Regex("\\s+"), " ").trim()
}

/**
 * Os postos da célula, pela ordem do portal e sem repetidos.
 *
 * Um dia pode ter o mesmo posto duas vezes na página (`StaffCrPr ES` em dois `<span>`); o dia tem
 * um posto, não dois — `distinct()` guarda a primeira ocorrência e a ordem.
 *
 * O posto passa por [normalizarPosto] como o do PDF: a página do portal já o traz limpo (`CC ES`) e
 * a normalização deixa-o igual, mas a regra do posto é uma só para todos os importadores.
 *
 * Quando a célula não tem `<span>` nenhum, vale o texto que sobra depois de tirados os parênteses e
 * o horário (`13:00-21:00 (08:00) CC ES` → `CC ES`): sem isso o dia ficava como turno e sem posto,
 * e a revisão não tinha o que mostrar.
 */
private fun postosDaCelula(celula: Element): List<String> {
    val dosSpans = celula.select("span")
        .map { normalizarPosto(it.text()) }
        .filter { it.isNotEmpty() }
    if (dosSpans.isNotEmpty()) return dosSpans.distinct()

    val sobra = HORARIO_DO_TURNO.replace(
        textoDaCelula(celula).replace(TEXTO_ENTRE_PARENTESES, " "),
        " "
    ).replace(Regex("\\s+"), " ").trim()
    return listOf(normalizarPosto(sobra)).filter { it.isNotEmpty() }
}

/** O estado do dia pela classe que o portal lhe põe. */
private fun estadoDaCelula(celula: Element): EstadoDia = when {
    celula.hasClass("date_vert") -> EstadoDia.HOJE
    celula.hasClass("date_bleu") -> EstadoDia.FUTURO
    celula.hasClass("date_rouge") -> EstadoDia.PASSADO
    else -> EstadoDia.DESCONHECIDO
}

/** As células `td` de uma linha: os `<th>` do cabeçalho da tabela não são dias nem turnos. */
private fun Element.celulas(): List<Element> = children().filter { it.tagName() == "td" }
