package pt.haconnect.predit.domain.calc

private val ABREVIATURAS_POSTO = mapOf(
    "CC ES" to "CC",
    "CC Emb ES" to "CC",
    "P6 ES" to "P6",
    "StaffCrPr ES" to "Staff",
    "LIS TAP TTA ES" to "TTA",
    "P80 ES" to "P80",
    "PMR ES" to "PMR",
    "P1 ES" to "P1",
    "GOC ES" to "GOC",
    "TRA ES" to "TRA",
    "Figo Maduro ES" to "FiGO M"
)

private val ESPACOS = Regex("\\s+")

/** Os hífenes que o PDF põe soltos entre o aeroporto e o posto: o `-` de `LIS CC - ES`. */
private val HIFENES_SOLTOS = setOf("-", "–", "—")

/**
 * O posto como os importadores o devem guardar: sem o aeroporto à frente e sem os hífenes soltos.
 *
 * Os dois formatos que a app lê escrevem o posto de maneira diferente:
 * - o PDF do Planete escreve `AEROPORTO POSTO - ZONA` (`LIS CC - ES`), com o aeroporto e um hífen
 *   solto;
 * - a página do portal não tem hífen nenhum (`CC ES`, `PMR CE`, `LIS TAP TTA ES`).
 *
 * É o hífen que distingue os dois. Sem ele, a primeira palavra de três maiúsculas pode ser um posto
 * (`PMR CE`, `GOC ES`) ou um posto composto que a app já conhece (`LIS TAP TTA ES` → `TTA`), e o
 * texto fica como está. Com ele, a primeira palavra é o aeroporto e sai — desde que seja um código
 * IATA (três maiúsculas) e que o resto ainda tenha um posto e a zona:
 *
 * - `LIS CC - ES` → `CC ES`;
 * - `LIS PMR - CE` → `PMR CE`;
 * - `LIS StaffCrPr - ES` → `StaffCrPr ES`;
 * - `PMR CE` e `LIS TAP TTA ES` ficam como estão (sem hífen).
 *
 * Sem esta limpeza o dia ficava com um posto que a app não conhece e o chip do calendário caía na
 * primeira palavra: `LIS` em vez de `CC`.
 */
fun normalizarPosto(texto: String?): String {
    if (texto.isNullOrBlank()) return ""
    val palavras = texto.trim().split(ESPACOS).filter { it.isNotEmpty() }
    val temHifenSolto = palavras.any { it in HIFENES_SOLTOS }
    val corpo = palavras.filterNot { it in HIFENES_SOLTOS }
    val tiraOAeroporto = temHifenSolto && corpo.size >= 3 && eCodigoIata(corpo.first())
    return (if (tiraOAeroporto) corpo.drop(1) else corpo).joinToString(" ")
}

private fun eCodigoIata(palavra: String) = palavra.length == 3 && palavra.all { it in 'A'..'Z' }

fun abreviarPosto(posto: String?): String? {
    if (posto.isNullOrBlank()) return null
    val trimmed = posto.trim()
    ABREVIATURAS_POSTO[trimmed]?.let { return it }
    // O PDF traz o aeroporto à frente (`LIS CC - ES`): o mapa é o da página do portal, por isso
    // volta a tentar-se com o posto normalizado. O texto original é tentado primeiro para o
    // `LIS TAP TTA ES` do mapa antigo continuar a dar `TTA`.
    val normalizado = normalizarPosto(trimmed)
    ABREVIATURAS_POSTO[normalizado]?.let { return it }
    // fallback: primeiro token, cortado a 5 caracteres
    return normalizado.substringBefore(" ").take(5).ifEmpty { null }
}
