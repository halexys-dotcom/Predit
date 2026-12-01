package pt.haconnect.predit.domain.importacao

import pt.haconnect.predit.domain.calc.formatarHoraMin
import pt.haconnect.predit.domain.calc.normalizarPosto
import java.time.LocalDate

/**
 * Lê o PDF "Planning individuel du 01/12/2026 au 31/12/2026" do Planete Online: uma tabela com uma
 * linha por dia (`sem | Jour | Date | Nom | Prénom | Début | Fin | Durée | Tâche | Code absence`).
 * O texto corrido sai uma linha por dia:
 *
 * ```
 * mardi 01/12/2026 SILVA Joao Off 00:00
 * mercredi 02/12/2026 SILVA Joao 12:00 20:00 08:00 LIS CC - ES
 * ```
 *
 * Uma linha de dia começa pelo dia da semana e pela data (o "du 01/12/2026" do título e a data do
 * rodapé não começam por um dia da semana). O nome é igual em todas as linhas e sai como prefixo
 * comum. Depois:
 * - `HH:MM HH:MM HH:MM` é um turno (início, fim, duração) e o texto que se segue é a tarefa (posto);
 * - `Off` sem mais nada é folga;
 * - qualquer outro texto (`FFERIAS`, na coluna "Code absence") é um código, para o utilizador
 *   associar a um tipo como na página do portal;
 * - `HH:MM` sozinho é a duração de um dia que o PDF não identificou — as colunas `Début`/`Fin` e o
 *   `Code absence` saem vazias (o Planete Pocket escreve `FFERIAS` na página e não no PDF). Fica com
 *   [CODIGO_SEM_HORARIO], para o utilizador responder na revisão, em vez de desaparecer.
 *
 * O resultado é uma [LeituraPortal], para o PDF passar pela mesma revisão que a página do portal.
 *
 * @return null quando o texto não tem nenhuma linha de dia — não é esta tabela, e quem chama segue
 *   para o parser da lista vertical ([parsePdfPlanner]).
 */
fun lerTabelaPdf(texto: String): LeituraPortal? {
    val linhas = texto.lines().mapNotNull { LINHA_DE_DIA.find(it.trim()) }
    if (linhas.isEmpty()) return null

    val restos = linhas.map { it.groupValues[5].trim().split(ESPACOS).filter(String::isNotEmpty) }
    val nome = prefixoDoNome(restos)

    val dias = mutableListOf<DiaPortal>()
    val avisos = mutableListOf<String>()
    val vistos = mutableSetOf<LocalDate>()

    linhas.zip(restos).forEach { (linha, palavras) ->
        val (dia, mes, ano) = linha.groupValues.subList(2, 5)
        val data = try {
            LocalDate.of(ano.toInt(), mes.toInt(), dia.toInt())
        } catch (_: Exception) {
            avisos.add("$dia/$mes/$ano: data inválida")
            return@forEach
        }
        if (!vistos.add(data)) return@forEach

        val diaLido = diaDaLinha(data, palavras.drop(nome).joinToString(" "))
        if (diaLido == null) avisos.add("$dia/$mes: linha sem horário nem código") else dias.add(diaLido)
    }

    if (dias.isEmpty()) throw IllegalArgumentException("o formato do PDF mudou")
    return LeituraPortal(dias.sortedBy { it.data }, avisos)
}

private val ESPACOS = Regex("\\s+")

private const val DIAS_DA_SEMANA =
    "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|" +
        "segunda(?:-feira)?|terça(?:-feira)?|terca(?:-feira)?|quarta(?:-feira)?|" +
        "quinta(?:-feira)?|sexta(?:-feira)?|sábado|sabado|domingo|" +
        "monday|tuesday|wednesday|thursday|friday|saturday|sunday"

/**
 * `mardi 01/12/2026 resto`. O número da semana (`51`) é uma célula fundida ao alto e pode sair na
 * mesma linha, antes do dia da semana.
 */
private val LINHA_DE_DIA = Regex(
    """^(?:\d{1,2}\s+)?($DIAS_DA_SEMANA)\s+(\d{2})/(\d{2})/(\d{4})\s*(.*)$""",
    RegexOption.IGNORE_CASE
)

/** `12:00 20:00 08:00`: início, fim e duração do turno. */
private val TURNO_NA_TABELA = Regex("""^(\d{1,2}):(\d{2})\s+(\d{1,2}):(\d{2})\s+(\d{1,2}):(\d{2})\s*(.*)$""")

private val HORA = Regex("""\d{1,2}:\d{2}""")

private const val MINUTOS_POR_DIA = 1440

/**
 * Quantas palavras do início são o nome: o prefixo comum a todas as linhas, parado antes da
 * primeira palavra com dígitos ou do `Off` (um mês só de folgas não pode comer a coluna Début).
 * Com uma linha só não há com que comparar: o nome é tudo o que vem antes do primeiro horário/Off.
 */
private fun prefixoDoNome(restos: List<List<String>>): Int {
    fun eDados(palavra: String) = palavra.any(Char::isDigit) || palavra.equals("Off", ignoreCase = true)
    val limite = restos.minOf { palavras -> palavras.indexOfFirst(::eDados).let { if (it < 0) palavras.size else it } }
    if (restos.size == 1) return limite
    var n = 0
    while (n < limite && restos.all { it[n] == restos[0][n] }) n++
    return n
}

/** O dia a partir do que vem depois do nome. Null se não houver nada. */
private fun diaDaLinha(data: LocalDate, resto: String): DiaPortal? {
    val base = DiaPortal(data = data, horasDiaMin = 0, tipo = TipoDiaPortal.CODIGO)
    val turno = TURNO_NA_TABELA.find(resto)
    if (turno != null) {
        val v = turno.groupValues
        val inicio = v[1].toInt() * 60 + v[2].toInt()
        val fim = v[3].toInt() * 60 + v[4].toInt()
        val duracao = v[5].toInt() * 60 + v[6].toInt()
        val tarefa = v[7].trim()
        return base.copy(
            tipo = TipoDiaPortal.TURNO,
            horasDiaMin = duracao,
            inicioMin = inicio,
            fimMin = fim,
            duracaoMin = duracao,
            // O PDF escreve o aeroporto à frente do posto (`LIS CC - ES`): guarda-se `CC ES`, como
            // o posto que vem da página do portal.
            postos = normalizarPosto(tarefa).let { posto ->
                if (posto.isEmpty()) emptyList() else listOf(posto)
            },
            // O turno que passa a meia-noite conta a partir das 24:00 e não dá a volta ao dia.
            aviso = if (Math.floorMod(fim - inicio, MINUTOS_POR_DIA) != duracao) {
                "a duração não bate com o horário"
            } else {
                null
            }
        )
    }

    // Sem turno: tira as horas (a duração `00:00`) e o `Off`; o que sobrar é um código de ausência.
    val palavras = resto.split(ESPACOS).filter { it.isNotEmpty() && !HORA.matches(it) }
    val temOff = palavras.any { it.equals("Off", ignoreCase = true) }
    val codigo = palavras.filterNot { it.equals("Off", ignoreCase = true) }.joinToString(" ")
    // A única hora que sobra quando não há turno é a coluna `Durée`. Com uma duração e sem horário
    // nem código, o PDF não diz o que o dia é (o Planete Pocket escreve `FFERIAS` só na página):
    // o dia entra como código por dizer, para o utilizador responder na revisão.
    val duracaoSemHorario = HORA.find(resto)?.value?.let(::minutosDeHora) ?: 0
    return when {
        codigo.isNotEmpty() -> base.copy(codigo = codigo)
        temOff -> base.copy(tipo = TipoDiaPortal.FOLGA)
        duracaoSemHorario > 0 -> base.copy(
            codigo = CODIGO_SEM_HORARIO,
            horasDiaMin = duracaoSemHorario,
            duracaoMin = duracaoSemHorario,
            aviso = "o PDF só traz a duração (${formatarHoraMin(duracaoSemHorario)}), " +
                "sem horário nem código"
        )

        else -> null
    }
}

/** `08:00` em minutos desde a meia-noite. */
private fun minutosDeHora(hora: String): Int {
    val partes = hora.split(":")
    return partes[0].toInt() * 60 + partes[1].toInt()
}
