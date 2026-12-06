package pt.haconnect.predit.domain.calc

import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * O cartão "Turno projetado substituído" do Detalhe do Dia, ou null quando não há nada a dizer.
 *
 * A ausência de um dia substitui o turno que a escala previa — mas só quando havia trabalho
 * previsto. Uma baixa num dia de folga (ou num feriado) não substituiu nada: o cartão dizia
 * "Turno projetado substituído: Folga (Folga)", que é falso e ainda repetia o nome entre
 * parênteses. Passa a aparecer só nos dias cujo turno projetado é de categoria TRABALHO.
 *
 * O parênteses com a abreviatura só se escreve quando acrescenta alguma coisa: nos tipos
 * genéricos da escala do PDF o nome e a abreviatura coincidem ("Turno (Turno)"), e aí fica só o
 * nome. A comparação ignora maiúsculas — "Turno"/"TURNO" é a mesma palavra.
 *
 * Função pura: o ecrã só mostra o que ela devolver, e é testável sem Compose.
 */
fun textoTurnoSubstituido(tipoProjetado: TipoTurno?): String? {
    if (tipoProjetado == null) return null
    if (tipoProjetado.categoria != CategoriaTurno.TRABALHO) return null

    val nome = tipoProjetado.nome
    val abreviatura = tipoProjetado.abreviatura
    val textoDoTurno = if (nome.equals(abreviatura, ignoreCase = true)) {
        nome
    } else {
        "$nome ($abreviatura)"
    }

    return "Turno projetado substituído: $textoDoTurno"
}
