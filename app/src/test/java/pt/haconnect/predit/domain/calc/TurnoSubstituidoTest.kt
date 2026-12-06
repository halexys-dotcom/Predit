package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * O cartão "Turno projetado substituído" do Detalhe do Dia.
 *
 * Dois defeitos que o Hugo viu no ecrã: uma baixa num dia de folga dizia que a folga tinha sido
 * substituída (não foi — não havia trabalho previsto) e um dia de um turno genérico do PDF
 * mostrava o nome duas vezes, "Turno (Turno)".
 */
class TurnoSubstituidoTest {

    private fun turno(
        nome: String,
        abreviatura: String,
        categoria: CategoriaTurno
    ): TipoTurno = TipoTurno(
        id = 1,
        nome = nome,
        abreviatura = abreviatura,
        cor = 0xFF1E88E5,
        categoria = categoria
    )

    @Test
    fun `turno de trabalho com abreviatura propria leva os parenteses`() {
        assertEquals(
            "Turno projetado substituído: Turno de Dia (P1)",
            textoTurnoSubstituido(turno("Turno de Dia", "P1", CategoriaTurno.TRABALHO))
        )
    }

    @Test
    fun `abreviatura igual ao nome nao se repete entre parenteses`() {
        assertEquals(
            "Turno projetado substituído: Turno",
            textoTurnoSubstituido(turno("Turno", "Turno", CategoriaTurno.TRABALHO))
        )
    }

    @Test
    fun `nome e abreviatura iguais so em maiusculas tambem nao se repetem`() {
        assertEquals(
            "Turno projetado substituído: Turno",
            textoTurnoSubstituido(turno("Turno", "TURNO", CategoriaTurno.TRABALHO))
        )
    }

    @Test
    fun `folga projetada nao tem cartao porque nada foi substituido`() {
        assertNull(textoTurnoSubstituido(turno("Folga", "Folga", CategoriaTurno.FOLGA)))
    }

    @Test
    fun `feriado projetado nao tem cartao`() {
        assertNull(textoTurnoSubstituido(turno("Feriado", "FER", CategoriaTurno.FERIADO)))
    }

    @Test
    fun `sem turno projetado nao ha cartao`() {
        assertNull(textoTurnoSubstituido(null))
    }
}
