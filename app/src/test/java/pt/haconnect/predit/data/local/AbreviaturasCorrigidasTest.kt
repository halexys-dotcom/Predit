package pt.haconnect.predit.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.ui.turnos.MAX_ABREVIATURA
import java.text.Normalizer

/**
 * Pendente 4: o acento que faltava na abreviatura das férias.
 *
 * O chip do calendário mostra a abreviatura, e o dia 30 de dezembro dizia "Ferias" enquanto o
 * editor de turnos dizia "Férias". A lista saiu do `PreditApplication` para
 * [ABREVIATURAS_A_CORRIGIR] para se poder fixar aqui, sem base de dados, o que o arranque
 * escreve — como `RubricasIniciaisTest` faz com a flag da conferência.
 */
class AbreviaturasCorrigidasTest {

    /** A correção que trouxe a lista: a abreviatura das férias, sem acento, volta a "Férias". */
    @Test
    fun `a abreviatura das ferias passa a ter acento`() {
        val ferias = ABREVIATURAS_A_CORRIGIR
            .single { it.categoria == CategoriaTurno.FERIAS }

        assertEquals("Ferias", ferias.antiga)
        assertEquals("Férias", ferias.nova)
    }

    /**
     * Cada correção tem de mudar alguma coisa — um par com os dois lados iguais seria um UPDATE
     * que não corrige nada e esconde o erro de escrita.
     */
    @Test
    fun `nenhuma correcao repete o texto antigo`() {
        for (correcao in ABREVIATURAS_A_CORRIGIR) {
            assertNotEquals(
                "a correção ${correcao.categoria} não muda nada",
                correcao.antiga,
                correcao.nova
            )
        }
    }

    /**
     * A correção só acrescenta acentos: tirando os diacríticos, a nova é a antiga. Se alguém
     * escrever aqui uma abreviatura diferente, isto apanha — o UPDATE é para corrigir o acento,
     * não para renomear o turno do utilizador.
     */
    @Test
    fun `a correcao so acrescenta acentos`() {
        for (correcao in ABREVIATURAS_A_CORRIGIR) {
            assertEquals(
                "a correção ${correcao.categoria} mudou mais do que o acento",
                correcao.antiga.lowercase(),
                semDiacriticos(correcao.nova.lowercase())
            )
        }
    }

    /** O campo da abreviatura (e o chip que a desenha) aceita 6 letras: "Férias" cabe. */
    @Test
    fun `a abreviatura corrigida cabe no campo`() {
        for (correcao in ABREVIATURAS_A_CORRIGIR) {
            assertTrue(
                "\"${correcao.nova}\" passa das $MAX_ABREVIATURA letras",
                correcao.nova.length <= MAX_ABREVIATURA
            )
        }
    }

    /** Compara duas grafias ignorando os acentos ("Férias" e "Ferias" ficam iguais). */
    private fun semDiacriticos(texto: String): String =
        Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
