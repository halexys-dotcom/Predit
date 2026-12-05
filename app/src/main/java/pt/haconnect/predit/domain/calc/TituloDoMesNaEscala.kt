package pt.haconnect.predit.domain.calc

import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * Degraus da escada do título "Mês Ano" da barra do calendário da Escala.
 *
 * O título tem um só tamanho-base e **nunca** leva reticências: quando "Dezembro 2026" não cabe no
 * espaço entre as setas, o texto encurta por esta ordem — e só depois é que o ecrã baixa a letra
 * (degrau d, que vive no `TituloDoMes` do EscalaScreen porque precisa de medir a fonte).
 */
enum class DegrauDoTitulo {
    /** "Dezembro 2026" — o nome por extenso. */
    COMPLETO,

    /** "Dezem 2026" — o mês cortado a 5 letras (os meses de 5 letras ou menos ficam inteiros). */
    CINCO_LETRAS,

    /** "Dez 2026" — o mês cortado a 3 letras. */
    TRES_LETRAS
}

/** O texto escolhido e o degrau onde ele parou (o ecrã só reduz a letra no último degrau). */
data class TituloEscolhido(val texto: String, val degrau: DegrauDoTitulo)

/** Os meses escrevem-se em português de Portugal, como no resto da app (`Locale("pt", "PT")`). */
private val LOCALE_PT = Locale("pt", "PT")

/**
 * Nome do mês por extenso com a inicial maiúscula: janeiro → "Janeiro", março → "Março".
 *
 * O `Month.getDisplayName` devolve o nome em minúsculas (é assim que se escreve no meio de uma
 * frase); o título é uma linha isolada e leva maiúscula, como já levava antes desta função existir.
 */
fun nomeDoMesPorExtenso(mes: Month): String {
    val nome = mes.getDisplayName(TextStyle.FULL, LOCALE_PT)
    return nome.replaceFirstChar { if (it.isLowerCase()) it.titlecase(LOCALE_PT) else it.toString() }
}

/**
 * Nome do mês cortado a [letras] letras: "Dezembro" → "Dezem" (5) → "Dez" (3).
 *
 * Os meses que já têm esse tamanho ou menos ficam inteiros ("Maio" a 5 letras é "Maio"). O corte é
 * seco, sem ponto nem reticências — é um nome abreviado, não um texto cortado por falta de espaço.
 */
fun abreviarNomeDoMes(mes: Month, letras: Int): String = nomeDoMesPorExtenso(mes).take(letras)

/**
 * Texto do título "Mês Ano" num degrau concreto: "Dezembro 2026", "Dezem 2026" ou "Dez 2026".
 */
fun tituloDoMes(mes: Month, ano: Int, degrau: DegrauDoTitulo = DegrauDoTitulo.COMPLETO): String {
    val nome = when (degrau) {
        DegrauDoTitulo.COMPLETO -> nomeDoMesPorExtenso(mes)
        DegrauDoTitulo.CINCO_LETRAS -> abreviarNomeDoMes(mes, 5)
        DegrauDoTitulo.TRES_LETRAS -> abreviarNomeDoMes(mes, 3)
    }
    return "$nome $ano"
}

/**
 * Nome completo do mês e ano ("Dezembro 2026") — a descrição de acessibilidade do título.
 *
 * Existe à parte de [escolherTituloDoMes] de propósito: o que se vê pode estar abreviado, mas quem
 * ouve o ecrã com o TalkBack ouve sempre o mês por extenso.
 */
fun tituloCompletoDoMes(mes: Month, ano: Int): String =
    tituloDoMes(mes, ano, DegrauDoTitulo.COMPLETO)

/**
 * A escada do título: devolve o primeiro degrau cujo texto **cabe**, medido por [cabe].
 *
 * [cabe] recebe o texto e responde se ele cabe na largura disponível — no ecrã é o `TextMeasurer`
 * com o corpo-base do título, aqui é o que o teste quiser. A ordem é a da fase 5, ronda 7:
 *
 * a) nome completo + ano — "Dezembro 2026";
 * b) mês a 5 letras + ano — "Dezem 2026";
 * c) mês a 3 letras + ano — "Dez 2026";
 * d) se nem "Dez 2026" couber, devolve-se o degrau c) e é o ecrã que reduz a letra até ao piso de
 *    22 sp (esta função não conhece fontes nem tamanhos).
 *
 * Nunca devolve reticências: um texto abreviado é "Dez", não "Dez…".
 */
fun escolherTituloDoMes(mes: Month, ano: Int, cabe: (String) -> Boolean): TituloEscolhido {
    val degraus = listOf(
        DegrauDoTitulo.COMPLETO,
        DegrauDoTitulo.CINCO_LETRAS,
        DegrauDoTitulo.TRES_LETRAS
    )
    val escolhido = degraus.firstOrNull { degrau -> cabe(tituloDoMes(mes, ano, degrau)) }
        ?: DegrauDoTitulo.TRES_LETRAS
    return TituloEscolhido(tituloDoMes(mes, ano, escolhido), escolhido)
}
