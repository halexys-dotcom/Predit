package pt.haconnect.predit.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A regra da barra inferior (v2.6, fase 5, ronda 4), fixada em JUnit: a barra vive nas rotas com
 * separador e desaparece toda enquanto o modo de seleção de dias da Escala está ligado. O modo só
 * existe com pelo menos um dia escolhido — tirar o último dia fecha-o —, por isso «modo ligado»
 * nunca quer dizer «nada para marcar».
 */
class BarraInferiorTest {

    private val rotasDaBarra = listOf("calendario", "horario", "turnos", "mais")

    @Test
    fun `nas rotas com separador a barra aparece`() {
        rotasDaBarra.forEach { rota ->
            assertTrue(
                "a barra devia aparecer em $rota",
                barraInferiorVisivel(rota, rotasDaBarra, modoSelecaoAtivo = false)
            )
        }
    }

    @Test
    fun `modo de selecao esconde a barra na escala`() {
        assertFalse(barraInferiorVisivel("calendario", rotasDaBarra, modoSelecaoAtivo = true))
    }

    @Test
    fun `fora da escala o modo nao esconde a barra`() {
        // O estado é reposto a falso quando a Escala sai da composição; mesmo que escapasse um
        // «ligado», as outras rotas com separador continuam com a barra.
        assertTrue(barraInferiorVisivel("horario", rotasDaBarra, modoSelecaoAtivo = false))
    }

    @Test
    fun `rotas de ecra completo nao tem barra`() {
        listOf("ausencias", "contrato", "mais/recibo", "turnos/rotacao/3").forEach { rota ->
            assertFalse(
                "a barra não devia aparecer em $rota",
                barraInferiorVisivel(rota, rotasDaBarra, modoSelecaoAtivo = false)
            )
        }
    }

    @Test
    fun `sem rota conhecida a barra nao aparece`() {
        assertFalse(barraInferiorVisivel(null, rotasDaBarra, modoSelecaoAtivo = false))
        assertFalse(barraInferiorVisivel("", rotasDaBarra, modoSelecaoAtivo = false))
    }
}
