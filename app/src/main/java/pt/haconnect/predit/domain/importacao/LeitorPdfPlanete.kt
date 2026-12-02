package pt.haconnect.predit.domain.importacao

import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.calc.normalizarPosto
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Uma palavra do PDF com a caixa onde foi desenhada.
 *
 * [y0] fica acima de [y1]: o eixo do Y cresce para baixo, como no `PDFTextStripper` do pdfbox
 * (`getYDirAdj()`), e não para cima como no papel.
 */
data class PalavraPdf(
    val pagina: Int,
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val texto: String
) {
    /** O meio da palavra na horizontal: é o que diz a que coluna ela pertence. */
    val meioX: Float get() = (x0 + x1) / 2f

    /** O meio da palavra na vertical: é o que diz a que linha (e a que dia) ela pertence. */
    val meioY: Float get() = (y0 + y1) / 2f
}

/**
 * Lê o PDF "Planning individuel du 01/12/2026 au 31/12/2026" do Planete Online **pelas posições das
 * palavras**, e não pelo texto corrido.
 *
 * O texto corrido chega para o PDF do Hugo (francês, A4), mas não para o de um colega: a Planete
 * Pocket gera o PDF na língua e no tamanho de página do telemóvel de quem o tira, e a versão em
 * inglês/Letter tem as colunas mais estreitas e as células partidas em duas linhas — `01/12/202`
 * + `6` num sítio, `Wednesda` + `y` noutro. Uma tabela partida em duas linhas visuais não se lê
 * linha a linha; lê-se por colunas e por faixas de Y.
 *
 * A tabela tem 11 colunas (`sem | Jour | Date | Nom | Prénom | Début | Fin | Durée | Tâche |
 * Code absence | Remarque`, com outros nomes em inglês). O cabeçalho é encontrado à volta da
 * palavra `Date` — que é igual nos dois idiomas — e o centro de cada coluna sai dos grupos de
 * palavras do cabeçalho (ver [colunasDaPagina]). A partir daí:
 *
 * - cada dia começa numa palavra da coluna da data que começa por `dd/mm/`;
 * - a faixa do dia vai de meio caminho da data anterior a meio caminho da seguinte, e todas as
 *   palavras dentro dela são desse dia (é o que apanha as células partidas em duas linhas);
 * - a data e o dia da semana juntam-se sem espaço, por linha e depois por X;
 * - as horas (`HH:MM`), o `Off` e o texto leem-se pelo tipo e não pela posição: a coluna da tarefa
 *   passa por cima das vizinhas e só se usa o X para separar os nomes do resto. As partes do texto
 *   vêm separadas por vírgulas, uma parte com hífen é uma tarefa (`LIS CC - ES` → `CC ES`) e uma
 *   parte com uma só palavra em maiúsculas é um código (`FFERIAS`).
 *
 * O resultado é uma [LeituraPortal], para o PDF passar pela mesma revisão que a página do portal.
 *
 * @return null quando não há cabeçalho de 11 colunas nenhum: não é esta tabela, e quem chama segue
 *   para o leitor antigo. Um PDF com o cabeçalho mas sem nenhuma linha de dia dá erro, porque aí o
 *   formato mudou.
 */
fun lerPdfPlanete(palavras: List<PalavraPdf>): LeituraPortal? {
    val paginas = palavras.groupBy { it.pagina }.toSortedMap()
    val cabecalhos = paginas.mapValues { (_, ws) -> colunasDaPagina(ws) }
    // "Se uma página não tiver cabeçalho, usa o da anterior." Nem toda a página o repete.
    val colunas = cabecalhos.values.firstOrNull { it != null } ?: return null

    val dias = mutableListOf<DiaPortal>()
    val avisos = mutableListOf<String>()
    for ((pagina, ws) in paginas) {
        dias += diasDaPagina(ws, cabecalhos[pagina] ?: colunas, avisos)
    }
    if (dias.isEmpty()) throw IllegalArgumentException("o formato do PDF mudou")

    val ordenados = dias.sortedBy { it.data }
    avisos += avisosDeIntegridade(paginas.values.toList(), ordenados)
    return LeituraPortal(ordenados, avisos)
}

/** O cabeçalho de 11 colunas está nesta extração? É o que decide quem lê o PDF. */
fun temCabecalhoPlanete(palavras: List<PalavraPdf>): Boolean =
    palavras.groupBy { it.pagina }.values.any { colunasDaPagina(it) != null }

/** A faixa de Y à volta da palavra `Date` onde cabe o cabeçalho (que pode ter duas ou três linhas). */
private const val MEIA_FAIXA_DO_CABECALHO_PT = 14f

/**
 * Folga, em X, entre duas palavras do cabeçalho da mesma coluna. `Début vacation` fica a 2,1 pt; as
 * colunas vizinhas ficam a 15 pt ou mais (medido nos dois PDFs: `Fin` está a 16,6 pt de `vacation`).
 */
private const val FOLGA_NO_CABECALHO_PT = 10f

/** Duas palavras a menos de 3 pt de distância em Y estão na mesma linha visual. */
private const val MESMA_LINHA_PT = 3f

private const val COLUNAS = 11
private const val MINUTOS_POR_DIA = 1440

/** `HH:MM` — início, fim e duração. */
private val HORA = Regex("""^(\d{1,2}):(\d{2})$""")

/** O começo de uma data partida: `01/12/202` (o `6` vem na linha de baixo). */
private val COMECO_DE_DATA = Regex("""^(\d{2})/(\d{2})/""")

/** O título: `du 01/12/2026 au 31/12/2026` / `from 01/12/2026 to 31/12/2026`. */
private val PERIODO = Regex(
    """(\d{2})/(\d{2})/(\d{4})\s+(?:au|to)\s+(\d{2})/(\d{2})/(\d{4})""",
    RegexOption.IGNORE_CASE
)

/** O rodapé: `Total heures 168.00` / `Total hours 196.00`. */
private val TOTAL_DE_HORAS = Regex(
    """Total\s+(?:heures|hours)\s+.*?(\d+)[.,](\d{2})""",
    RegexOption.IGNORE_CASE
)

/** `lundi`/`monday` → o dia da semana. Só estas duas línguas: é o que a Planete escreve. */
private val DIAS_DA_SEMANA = mapOf(
    "lundi" to DayOfWeek.MONDAY,
    "mardi" to DayOfWeek.TUESDAY,
    "mercredi" to DayOfWeek.WEDNESDAY,
    "jeudi" to DayOfWeek.THURSDAY,
    "vendredi" to DayOfWeek.FRIDAY,
    "samedi" to DayOfWeek.SATURDAY,
    "dimanche" to DayOfWeek.SUNDAY,
    "monday" to DayOfWeek.MONDAY,
    "tuesday" to DayOfWeek.TUESDAY,
    "wednesday" to DayOfWeek.WEDNESDAY,
    "thursday" to DayOfWeek.THURSDAY,
    "friday" to DayOfWeek.FRIDAY,
    "saturday" to DayOfWeek.SATURDAY,
    "sunday" to DayOfWeek.SUNDAY
)

/**
 * O centro X de cada uma das 11 colunas, a partir da linha do cabeçalho.
 *
 * O cabeçalho pode estar partido em duas ou três linhas visuais (o inglês parte `Week`, `First
 * name` e `Duration`), por isso a procura é uma faixa de ±14 pt à volta de `Date` e não uma linha.
 * As palavras dessa faixa ordenam-se por X e juntam-se enquanto a folga entre uma e a seguinte for
 * ≤ 10 pt: cada grupo é uma coluna. Com 11 grupos — nem mais nem menos — o cabeçalho é este.
 *
 * @return null quando a página não tem o cabeçalho (ou tem outro número de colunas).
 */
private fun colunasDaPagina(pagina: List<PalavraPdf>): List<Float>? {
    val data = pagina.firstOrNull { it.texto == "Date" } ?: return null
    val faixa = pagina
        .filter { abs(it.meioY - data.meioY) <= MEIA_FAIXA_DO_CABECALHO_PT }
        .sortedBy { it.x0 }

    val grupos = mutableListOf<MutableList<PalavraPdf>>()
    for (palavra in faixa) {
        val grupo = grupos.lastOrNull()
        val folga = palavra.x0 - (grupo?.maxOf { it.x1 } ?: 0f)
        if (grupo != null && folga <= FOLGA_NO_CABECALHO_PT) {
            grupo.add(palavra)
        } else {
            grupos.add(mutableListOf(palavra))
        }
    }
    if (grupos.size != COLUNAS) return null
    return grupos.map { grupo -> (grupo.first().x0 + grupo.maxOf { it.x1 }) / 2f }
}

/**
 * Os dias de uma página: cada dia é a faixa de Y entre meio caminho da data anterior e meio caminho
 * da seguinte (ver [faixaDoDia]), e tudo o que está dentro da faixa é desse dia.
 *
 * As colunas que contam são a data (para achar os dias) e o nome (para saber onde começa o resto):
 * o resto — horas, `Off`, tarefa, código, observação — lê-se pelo tipo e não pela posição, porque a
 * coluna da tarefa passa por cima das vizinhas.
 */
private fun diasDaPagina(
    ws: List<PalavraPdf>,
    colunas: List<Float>,
    avisos: MutableList<String>
): List<DiaPortal> {
    val depoisDoDia = (colunas[1] + colunas[2]) / 2f       // Jour | Date
    val antesDoNome = (colunas[2] + colunas[3]) / 2f       // Date | Nom
    val depoisDoNome = (colunas[4] + colunas[5]) / 2f      // Prénom | Début
    val depoisDaTarefa = (colunas[8] + colunas[9]) / 2f    // Tâche | Code

    val yDoCabecalho = ws.firstOrNull { it.texto == "Date" }?.meioY
    val ancoras = ws
        .filter { it.meioX > depoisDoDia && it.meioX < antesDoNome }
        .filter { COMECO_DE_DATA.containsMatchIn(it.texto) }
        .filter { yDoCabecalho == null || it.meioY > yDoCabecalho }
        .sortedBy { it.meioY }
    if (ancoras.isEmpty()) return emptyList()

    // A última faixa não pode comer a linha do "Total heures" (é ela que fecha o rodapé da página).
    val yDoTotal = ws.firstOrNull { it.texto.equals("Total", ignoreCase = true) }?.meioY

    val dias = mutableListOf<DiaPortal>()
    for ((indice, ancora) in ancoras.withIndex()) {
        val faixa = faixaDoDia(ancora, ancoras, indice, yDoTotal)
        val palavrasDoDia = ws.filter { it.meioY >= faixa.first && it.meioY < faixa.second }

        val textoDaData = juntarNaColuna(palavrasDoDia, depoisDoDia, antesDoNome)
        val data = dataDe(textoDaData)
        if (data == null) {
            avisos.add("${textoDaData.ifEmpty { ancora.texto }}: data ilegível")
            continue
        }
        val curta = data.format(DATA_CURTA)

        val diaDaSemana = juntarNaColuna(palavrasDoDia, (colunas[0] + colunas[1]) / 2f, depoisDoDia)
        avisoDoDiaDaSemana(curta, data, diaDaSemana, avisos)

        val resto = palavrasDoDia.filter { it.meioX > depoisDoNome }
        val horas = resto
            .filter { HORA.matches(it.texto) }
            .sortedBy { it.meioX }
            .map { minutosDe(it.texto) }
        val temOff = resto.any { it.texto.equals("Off", ignoreCase = true) }
        val texto = resto.filterNot { HORA.matches(it.texto) || it.texto.equals("Off", true) }
        val partes = partesDoTexto(texto, depoisDaTarefa)
        val tarefas = partes.filter { it.temHifen }
        val codigo = partes.firstOrNull { !it.temHifen && it.eCodigo }?.texto
        val postos = tarefas.map { normalizarPosto(it.texto) }.filter { it.isNotEmpty() }.distinct()
        val postoOriginal = tarefas.joinToString(", ") { it.texto }.ifEmpty { null }
        val base = DiaPortal(data = data, horasDiaMin = 0, tipo = TipoDiaPortal.CODIGO)
        val semHoras = horas.firstOrNull()
        val dia = when {
            // Um `Off` na linha ganha a tudo: a duração (`00:00`) é só a coluna `Durée` da folga.
            temOff -> base.copy(tipo = TipoDiaPortal.FOLGA)

            horas.size >= 2 -> {
                val inicio = horas[0]
                val fim = horas[1]
                // Aritmética modular: um turno da noite atravessa a meia-noite (16:00-07:00 = 15 h).
                val bruta = Math.floorMod(fim - inicio, MINUTOS_POR_DIA)
                val duracao = horas.getOrNull(2) ?: bruta
                base.copy(
                    tipo = TipoDiaPortal.TURNO,
                    horasDiaMin = duracao,
                    inicioMin = inicio,
                    fimMin = fim,
                    duracaoMin = duracao,
                    postos = postos,
                    postoOriginal = postoOriginal,
                    aviso = if (duracao != bruta) "a duração não bate com o horário" else null
                )
            }

            codigo != null -> base.copy(
                tipo = TipoDiaPortal.CODIGO,
                horasDiaMin = semHoras ?: 0,
                duracaoMin = semHoras,
                postoOriginal = postoOriginal,
                codigo = codigo
            )

            // Só a duração e uma tarefa: o PDF diz 8 h mas não diz de que horas. O dia não se perde
            // nem se adivinha — entra na revisão desmarcado, para o utilizador o registar à mão.
            semHoras != null && postos.isNotEmpty() -> {
                avisos.add(
                    "$curta: ${horasEmPalavras(semHoras)} em ${postos.joinToString(" + ")} " +
                        "sem hora de início e de fim"
                )
                base.copy(
                    tipo = TipoDiaPortal.SEM_HORARIO,
                    horasDiaMin = semHoras,
                    duracaoMin = semHoras,
                    postos = postos,
                    postoOriginal = postoOriginal,
                    aviso = "O PDF diz ${horasEmPalavras(semHoras)} em " +
                        "${postos.joinToString(" + ")}, mas sem hora de início e de fim. " +
                        "Regista este dia à mão."
                )
            }

            // Só a duração, sem tarefa nem código (`08:00` sozinho): o Planete Pocket escreve
            // `FFERIAS` na página e não no PDF. Fica como código por dizer, como sempre ficou.
            semHoras != null -> base.copy(
                tipo = TipoDiaPortal.CODIGO,
                horasDiaMin = semHoras,
                duracaoMin = semHoras,
                codigo = CODIGO_SEM_HORARIO,
                aviso = "o PDF só traz a duração (${formatarHoraMin(semHoras)}), " +
                    "sem horário nem código"
            )

            else -> {
                val tudo = palavrasDoDia.joinToString(" ") { it.texto }
                avisos.add("$curta: linha sem horário, sem Off e sem código: $tudo")
                continue
            }
        }
        dias.add(dia)
    }
    return dias
}

/**
 * O topo e a base da faixa do dia: de meio caminho da data anterior a meio caminho da seguinte.
 *
 * A última data da página não tem uma seguinte; usa o passo de cima e nunca passa do `Total`. A
 * primeira usa o passo de baixo. Sem passo nenhum (uma página com um dia só), a faixa é a linha.
 */
private fun faixaDoDia(
    ancora: PalavraPdf,
    ancoras: List<PalavraPdf>,
    indice: Int,
    yDoTotal: Float?
): Pair<Float, Float> {
    val passo = when {
        indice < ancoras.lastIndex -> ancoras[indice + 1].meioY - ancora.meioY
        indice > 0 -> ancora.meioY - ancoras[indice - 1].meioY
        else -> 0f
    }
    if (passo <= 0f) {
        return (ancora.meioY - MEIA_FAIXA_DO_CABECALHO_PT) to (ancora.meioY + MEIA_FAIXA_DO_CABECALHO_PT)
    }
    val topo = ancora.meioY - passo / 2f
    var base = ancora.meioY + passo / 2f
    if (yDoTotal != null && yDoTotal > ancora.meioY && yDoTotal < base) base = yDoTotal
    return topo to base
}

private val DATA_COMPLETA = Regex("""^(\d{2})/(\d{2})/(\d{4})$""")

private val DATA_CURTA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * As palavras de uma página agrupadas por linha visual (de cima para baixo) e, dentro da linha, da
 * esquerda para a direita.
 *
 * É a única ordem que serve para juntar células partidas: `01/12/202` + `6` e `Wednesda` + `y` só
 * se leem na ordem certa por linha e depois por X, nunca só por X.
 */
private fun linhas(ws: List<PalavraPdf>): List<List<PalavraPdf>> {
    val grupos = mutableListOf<MutableList<PalavraPdf>>()
    for (palavra in ws.sortedBy { it.meioY }) {
        val grupo = grupos.lastOrNull()
        if (grupo != null && abs(palavra.meioY - grupo.first().meioY) <= MESMA_LINHA_PT) {
            grupo.add(palavra)
        } else {
            grupos.add(mutableListOf(palavra))
        }
    }
    return grupos.map { grupo -> grupo.sortedBy { it.x0 } }
}

/** As palavras em ordem de leitura: linha a linha, e da esquerda para a direita. */
private fun emOrdemDeLeitura(ws: List<PalavraPdf>): List<PalavraPdf> = linhas(ws).flatten()

/** O texto de uma coluna, com as células partidas juntas **sem espaço** (`01/12/202` + `6`). */
private fun juntarNaColuna(ws: List<PalavraPdf>, de: Float, ate: Float): String =
    linhas(ws.filter { it.meioX > de && it.meioX < ate })
        .joinToString("") { linha -> linha.joinToString("") { it.texto } }

/** A data de uma célula já juntada (`01/12/2026`), ou null se o texto não for uma data. */
private fun dataDe(texto: String): LocalDate? {
    val (dia, mes, ano) = DATA_COMPLETA.find(texto.trim())?.destructured ?: return null
    return try {
        LocalDate.of(ano.toInt(), mes.toInt(), dia.toInt())
    } catch (_: Exception) {
        null
    }
}

/** `16:00` em minutos desde a meia-noite. */
private fun minutosDe(hora: String): Int {
    val (horas, minutos) = HORA.find(hora)?.destructured ?: return 0
    return horas.toInt() * 60 + minutos.toInt()
}

/** `8h`, `8h30` — como se diz uma duração de um dia no aviso da revisão. */
private fun horasEmPalavras(minutos: Int): String {
    val horas = minutos / 60
    val resto = minutos % 60
    return if (resto == 0) "${horas}h" else "${horas}h${resto.toString().padStart(2, '0')}"
}

/** O dia da semana do PDF bate com a data? Um dia da semana desconhecido também é aviso. */
private fun avisoDoDiaDaSemana(
    curta: String,
    data: LocalDate,
    lido: String,
    avisos: MutableList<String>
) {
    if (lido.isEmpty()) return
    when (val esperado = DIAS_DA_SEMANA[lido.lowercase()]) {
        null -> avisos.add("$curta: dia da semana inesperado '$lido'")
        data.dayOfWeek -> Unit
        else -> avisos.add("$curta: o dia da semana não bate com a data")
    }
}

/**
 * Uma parte do texto de um dia: o que fica entre duas vírgulas (`LIS CC - ES`).
 *
 * - com hífen é uma **tarefa** (`LIS CC - ES`, `LIS FigoM - ES`);
 * - uma só palavra em maiúsculas é um **código** de ausência (`FFERIAS`, `FEST`);
 * - uma parte que já começa na coluna do código também é um código, mesmo com espaços: é o que
 *   permite ler um código escrito por extenso sem o confundir com uma observação.
 */
private data class ParteDoTexto(val texto: String, val x0: Float, val depoisDaTarefa: Float) {
    val temHifen: Boolean get() = texto.any { it == '-' || it == '–' || it == '—' }

    val eCodigo: Boolean get() = eUmaPalavraEmMaiusculas(texto) || x0 > depoisDaTarefa
}

private fun eUmaPalavraEmMaiusculas(texto: String): Boolean {
    val palavra = texto.trim()
    if (palavra.isEmpty() || palavra.any { it.isWhitespace() }) return false
    if (palavra.any { it.isDigit() } || palavra.none { it.isLetter() }) return false
    return palavra.all { !it.isLetter() || it.isUpperCase() }
}

/**
 * O texto de um dia partido pelas vírgulas que o PDF escreve entre as tarefas. As palavras são
 * juntadas na ordem de leitura antes de partir: `ES,` fecha a parte, e a tarefa que continua na
 * linha de baixo (`LIS` / `FigoM - ES`) fica na mesma parte.
 */
private fun partesDoTexto(palavras: List<PalavraPdf>, depoisDaTarefa: Float): List<ParteDoTexto> {
    val partes = mutableListOf<ParteDoTexto>()
    var atual = mutableListOf<PalavraPdf>()

    fun fechar() {
        if (atual.isEmpty()) return
        val texto = atual.joinToString(" ") { it.texto }.trim().trimEnd(',').trim()
        if (texto.isNotEmpty()) partes.add(ParteDoTexto(texto, atual.minOf { it.x0 }, depoisDaTarefa))
        atual = mutableListOf()
    }

    for (palavra in emOrdemDeLeitura(palavras)) {
        atual.add(palavra)
        if (palavra.texto.endsWith(",")) fechar()
    }
    fechar()
    return partes
}

/**
 * As duas verificações de integridade do PDF: o número de dias do título e o `Total heures` do
 * rodapé. O título muda com o idioma (`du … au …` / `from … to …`), por isso procura-se o texto, e
 * não a língua.
 */
private fun avisosDeIntegridade(
    paginas: List<List<PalavraPdf>>,
    dias: List<DiaPortal>
): List<String> {
    val avisos = mutableListOf<String>()
    val texto = paginas.joinToString(" ") { pagina ->
        emOrdemDeLeitura(pagina).joinToString(" ") { it.texto }
    }

    PERIODO.find(texto)?.let { achado ->
        val (d0, m0, a0, d1, m1, a1) = achado.destructured
        val de = dataDe("$d0/$m0/$a0")
        val ate = dataDe("$d1/$m1/$a1")
        if (de != null && ate != null) {
            val esperados = ChronoUnit.DAYS.between(de, ate).toInt() + 1
            if (esperados != dias.size) {
                avisos.add("o título diz $esperados dias mas li ${dias.size}")
            }
        }
    }

    TOTAL_DE_HORAS.find(texto)?.let { achado ->
        val horas = achado.groupValues[1].toInt()
        val centesimos = achado.groupValues[2].toInt()
        val total = horas * 60 + centesimos * 60 / 100
        val lido = dias
            .filter { it.tipo == TipoDiaPortal.TURNO || it.tipo == TipoDiaPortal.SEM_HORARIO }
            .sumOf { it.duracaoMin ?: 0 }
        if (total != lido) {
            avisos.add(
                "o Total de horas do PDF (${formatarHoraMin(total)}) não bate com a soma dos " +
                    "dias (${formatarHoraMin(lido)})"
            )
        }
    }
    return avisos
}

