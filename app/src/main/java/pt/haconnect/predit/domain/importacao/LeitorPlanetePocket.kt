package pt.haconnect.predit.domain.importacao

import org.jsoup.Jsoup
import java.time.LocalDate

/**
 * Lê a página `my.planete-pocket.fr/planning` guardada pelo Chrome (`.mht`).
 *
 * É um calendário de um mês: o título diz o mês (`dezembro de 2026`) e cada dia é um
 * `<button aria-label="2 de dezembro">` com o número do dia e o que há nesse dia:
 * - `12:00 20:00` (início e fim, em duas linhas) é um turno — a página não traz posto nem duração;
 * - `Rest` é folga;
 * - qualquer outro texto é um código (`FFERIAS`), para o utilizador associar a um tipo;
 * - vazio é um dia de fora do mês (os da semana do mês anterior/seguinte) e fica de fora.
 *
 * O ano não vem nos botões: vem do título. Um botão de janeiro numa página de dezembro é do ano
 * seguinte, e um de dezembro numa página de janeiro é do ano anterior.
 *
 * @return null quando a página não é do Planete Pocket (não tem botões de dia).
 * @throws IllegalArgumentException quando tem os botões mas não o título com o mês, ou nenhum dia.
 */
fun lerPlanetePocket(html: String): LeituraPortal? {
    val documento = Jsoup.parse(html, "")
    val botoes = documento.select("button[aria-label]").mapNotNull { botao ->
        val rotulo = DIA_NO_ROTULO.matchEntire(botao.attr("aria-label").trim()) ?: return@mapNotNull null
        val mes = MESES[rotulo.groupValues[2].lowercase()] ?: return@mapNotNull null
        Triple(rotulo.groupValues[1].toInt(), mes, botao.text())
    }
    if (botoes.isEmpty()) return null

    val titulo = MES_E_ANO.findAll(documento.text())
        .firstOrNull { MESES.containsKey(it.groupValues[1].lowercase()) }
        ?: throw IllegalArgumentException("não encontrei o mês da página")
    val mesDaPagina = MESES.getValue(titulo.groupValues[1].lowercase())
    val anoDaPagina = titulo.groupValues[2].toInt()

    val dias = mutableListOf<DiaPortal>()
    val avisos = mutableListOf<String>()
    for ((numero, mes, texto) in botoes) {
        val ano = when (mes - mesDaPagina) {
            11 -> anoDaPagina - 1
            -11 -> anoDaPagina + 1
            else -> anoDaPagina
        }
        val data = try {
            LocalDate.of(ano, mes, numero)
        } catch (_: Exception) {
            continue
        }
        // O texto do botão começa pelo número do dia (`02 12:00 20:00`).
        val conteudo = texto.trim().removePrefix(texto.trim().takeWhile(Char::isDigit)).trim()
        val dia = diaDoConteudo(data, conteudo)
        when {
            dia != null -> dias.add(dia)
            mes == mesDaPagina -> avisos.add("%02d/%02d: dia sem nada na página".format(numero, mes))
        }
    }

    if (dias.isEmpty()) throw IllegalArgumentException("o formato do Planete Pocket mudou")
    return LeituraPortal(dias.distinctBy { it.data }.sortedBy { it.data }, avisos)
}

/** `2 de dezembro`. */
private val DIA_NO_ROTULO = Regex("""(\d{1,2}) de (\p{L}+)""")

/** `dezembro de 2026`. */
private val MES_E_ANO = Regex("""(?i)\b(\p{L}+) de (\d{4})\b""")

/** `12:00 20:00`: início e fim. */
private val TURNO_NO_CALENDARIO = Regex("""^(\d{1,2}):(\d{2})\s+(\d{1,2}):(\d{2})$""")

private val MESES = mapOf(
    "janeiro" to 1, "fevereiro" to 2, "março" to 3, "marco" to 3, "abril" to 4, "maio" to 5,
    "junho" to 6, "julho" to 7, "agosto" to 8, "setembro" to 9, "outubro" to 10,
    "novembro" to 11, "dezembro" to 12
)

private fun diaDoConteudo(data: LocalDate, conteudo: String): DiaPortal? {
    val base = DiaPortal(data = data, horasDiaMin = 0, tipo = TipoDiaPortal.CODIGO)
    val turno = TURNO_NO_CALENDARIO.find(conteudo)
    return when {
        conteudo.isEmpty() -> null
        conteudo.equals("Rest", ignoreCase = true) || conteudo.equals("Off", ignoreCase = true) ->
            base.copy(tipo = TipoDiaPortal.FOLGA)
        turno != null -> {
            val v = turno.groupValues
            val inicio = v[1].toInt() * 60 + v[2].toInt()
            val fim = v[3].toInt() * 60 + v[4].toInt()
            // A página não traz a duração: é a do horário (um turno da noite dá a volta ao dia).
            val duracao = Math.floorMod(fim - inicio, 1440)
            base.copy(
                tipo = TipoDiaPortal.TURNO,
                horasDiaMin = duracao,
                inicioMin = inicio,
                fimMin = fim,
                duracaoMin = duracao
            )
        }
        else -> base.copy(codigo = conteudo)
    }
}
