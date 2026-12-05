package pt.haconnect.predit.ui.turnos

/** As 6 letras que o campo da abreviatura aceita (e que o calendário sabe desenhar). */
internal const val MAX_ABREVIATURA = 6

/**
 * Palavras que não nomeiam o turno: dizem que é um turno, não qual é.
 * Sem esta lista, "Turno da tarde" e "Turno da noite" davam os dois "Turno" — e o calendário
 * mostrava a mesma abreviatura em todos os chips.
 */
private val PALAVRAS_QUE_NAO_NOMEIAM = setOf("turno", "de", "da", "do", "dos", "das")

/**
 * Propõe a abreviatura de um tipo de turno a partir do nome (v2.6, fase 4): a primeira palavra que
 * diga alguma coisa, cortada em [maximo] letras e com a inicial em maiúscula.
 *
 * Regras:
 *  - "turno", "de", "da", "do", "dos" e "das" não contam — "Turno da tarde" nomeia uma *tarde*;
 *  - conta a primeira palavra que sobra, com os acentos como estão escritos: "Turno da manhã" →
 *    "Manhã" (a abreviatura vive num chip, não num teclado);
 *  - corta nas [maximo] letras: "Turno da noite" → "Noite", "Turno administrativo" → "Admini";
 *  - só a primeira letra é mexida: "TARDE" fica "TARDE" (o utilizador escreveu assim).
 *
 * Um nome sem nenhuma palavra que diga alguma coisa — vazio, só espaços, ou só "Turno das" —
 * devolve "". Não se inventa uma abreviatura a partir de nada: o campo fica por preencher e a
 * validação de sempre (> 0 e ≤ 6) pede uma ao utilizador, em vez de gravar um "Turno" às escuras.
 *
 * Função pura (sem Compose e sem estado), para o teste a fixar em JUnit — como [abreviaturaSugerida]
 * não sabe se é um turno novo ou um turno a editar: quem decide se a sugestão ainda manda é o
 * editor (o `abreviaturaTocada`), e é por isso que a abreviatura de um turno gravado nunca é
 * substituída por esta função.
 */
internal fun abreviaturaSugerida(nome: String, maximo: Int = MAX_ABREVIATURA): String {
    val palavra = nome
        .trim()
        .split(Regex("\\s+"))
        .firstOrNull { it.isNotEmpty() && it.lowercase() !in PALAVRAS_QUE_NAO_NOMEIAM }
        ?: return ""
    return palavra.take(maximo).replaceFirstChar { it.uppercase() }
}
