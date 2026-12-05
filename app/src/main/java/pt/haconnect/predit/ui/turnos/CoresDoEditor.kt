package pt.haconnect.predit.ui.turnos

import pt.haconnect.predit.domain.model.TipoTurno

/**
 * As cores que o editor de turnos mostra (v2.6, fase 4 — acerto): são as **24** de [PALETA_CORES],
 * pela ordem da paleta, em três linhas de oito.
 *
 * A primeira versão da fase 4 oferecia só 12; voltou-se às 24 de sempre, com a marcação das cores
 * já usadas por outros turnos (um pontinho ao centro), que é como o editor estável funcionava.
 * A paleta continua a ser a única definição das cores que a app grava — esta lista só decide a
 * ordem em que se oferecem e o nome que a acessibilidade lê.
 *
 * Um turno antigo pode ter uma cor que já não esteja na paleta: essa cor não se perde, aparece como
 * bolinha extra por baixo da grelha, já escolhida (ver [nomeDaCor], que devolve `null`).
 */
internal data class CorDoTurno(
    /** ARGB, como em `TipoTurno.cor` e em [PALETA_CORES]. */
    val hex: Long,
    /** O nome que a acessibilidade lê em voz alta (e que os testes usam para falar das cores). */
    val nome: String
)

/** Quantas bolinhas por linha: 24 cores em três linhas de oito. */
internal const val CORES_POR_LINHA = 8

internal val CORES_DO_EDITOR = listOf(
    // Linha 1 — vermelhos, laranjas, amarelos
    CorDoTurno(0xFFC62828L, "vermelho escuro"),
    CorDoTurno(0xFFE53935L, "vermelho"),
    CorDoTurno(0xFFEF6C00L, "laranja escuro"),
    CorDoTurno(0xFFFB8C00L, "laranja"),
    CorDoTurno(0xFFF9A825L, "amarelo escuro"),
    CorDoTurno(0xFFFDD835L, "amarelo"),
    CorDoTurno(0xFF827717L, "azeitona"),
    CorDoTurno(0xFF9E9D24L, "verde-lima escuro"),

    // Linha 2 — verdes, teals, azuis claros
    CorDoTurno(0xFF2E7D32L, "verde escuro"),
    CorDoTurno(0xFF43A047L, "verde"),
    CorDoTurno(0xFF00897BL, "verde-água escuro"),
    CorDoTurno(0xFF00ACC1L, "ciano"),
    CorDoTurno(0xFF0288D1L, "azul escuro"),
    CorDoTurno(0xFF039BE5L, "azul claro"),
    CorDoTurno(0xFF3949ABL, "azul-índigo"),
    CorDoTurno(0xFF5E35B1L, "roxo escuro"),

    // Linha 3 — roxos, rosas, neutros
    CorDoTurno(0xFF8E24AAL, "roxo"),
    CorDoTurno(0xFFAB47BCL, "lilás"),
    CorDoTurno(0xFFC2185BL, "rosa escuro"),
    CorDoTurno(0xFFD81B60L, "rosa"),
    CorDoTurno(0xFF6D4C41L, "castanho"),
    CorDoTurno(0xFF546E7AL, "cinzento-azulado"),
    CorDoTurno(0xFF37474FL, "cinzento escuro"),
    CorDoTurno(0xFF212121L, "quase preto")
)

/** O nome de uma cor da paleta; `null` quando é a cor de um turno antigo, fora das 24. */
internal fun nomeDaCor(hex: Long): String? = CORES_DO_EDITOR.firstOrNull { it.hex == hex }?.nome

/**
 * As cores que **outros** turnos ativos estão a usar, com o nome de cada um (o aviso discreto
 * "esta cor já está a ser usada pelo turno X" precisa do nome; o pontinho só precisa da chave).
 *
 * O turno que se está a editar fica de fora: a cor dele não é "de outro turno", é a dele — e nesse
 * caso o que marca a bolinha é o contorno, não o pontinho. Num turno novo `turnoEmEdicaoId` é 0, e
 * nenhum tipo gravado tem id 0.
 */
internal fun coresEmUsoPorOutrosTurnos(
    tipos: List<TipoTurno>,
    turnoEmEdicaoId: Long
): Map<Long, String> = tipos
    .filter { it.ativo && it.id != turnoEmEdicaoId }
    .associateBy({ it.cor }, { it.nome })

/**
 * A cor sugerida para um turno novo: a primeira das 24 que nenhum outro turno ativo usa.
 *
 * Com a paleta toda ocupada (situação legítima) devolve a primeira — mais vale repetir uma cor do
 * que não deixar gravar. A sugestão nunca escreve por cima da escolha do utilizador.
 */
internal fun corSugerida(coresEmUso: Set<Long>): Long =
    CORES_DO_EDITOR.map { it.hex }.firstOrNull { it !in coresEmUso }
        ?: CORES_DO_EDITOR.first().hex

/**
 * Se a bolinha leva o pontinho do centro: leva quando **outro** turno usa essa cor e ela não é a
 * que está escolhida — a escolhida já se distingue pelo contorno, e um pontinho dentro do contorno
 * só confundia.
 */
internal fun mostraPontinho(
    hex: Long,
    coresEmUso: Set<Long>,
    corSelecionada: Long
): Boolean = hex in coresEmUso && hex != corSelecionada
