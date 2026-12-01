package pt.haconnect.predit.domain.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * A página `my.planete-pocket.fr/planning`, com o mesmo desenho do `.mht` de dezembro de 2026
 * (botões `aria-label="2 de dezembro"` com o dia e o turno em duas linhas).
 */
class LeitorPlanetePocketTest {

    private fun botao(rotulo: String, numero: String, conteudo: String = "") =
        """<button aria-label="$rotulo" role="button"><div><div dir="auto">$numero</div></div>""" +
            (if (conteudo.isEmpty()) "" else """<div dir="auto">$conteudo</div>""") + "</button>"

    private fun pagina(titulo: String, vararg botoes: String) = """
        <html><body>
        <button aria-label="Previous month"></button>
        <div dir="auto">$titulo</div>
        <button aria-label="Next month"></button>
        ${botoes.joinToString("\n")}
        </body></html>
    """.trimIndent()

    private val dezembro = pagina(
        "dezembro de 2026",
        botao("30 de novembro", "30"),
        botao("1 de dezembro", "01", "Rest"),
        botao("2 de dezembro", "02", "12:00\n20:00"),
        botao("3 de dezembro", "03", "11:59\n19:59"),
        botao("4 de dezembro", "04", "FFERIAS"),
        botao("5 de dezembro", "05", "22:00\n06:00"),
        botao("1 de janeiro", "01")
    )

    private fun LeituraPortal.dia(data: String) = dias.single { it.data == LocalDate.parse(data) }

    @Test
    fun `pagina sem botoes de dia nao e do Planete Pocket`() {
        assertNull(lerPlanetePocket("<html><table><tr><td class=\"jour\">x</td></tr></table></html>"))
    }

    @Test
    fun `le os dias do mes e deixa de fora os vazios dos outros meses`() {
        val leitura = lerPlanetePocket(dezembro)!!

        assertTrue("avisos: ${leitura.avisos}", leitura.avisos.isEmpty())
        assertEquals(5, leitura.dias.size)
        assertEquals(LocalDate.of(2026, 12, 1), leitura.dias.first().data)
    }

    @Test
    fun `turno le inicio fim e duracao`() {
        val dia = lerPlanetePocket(dezembro)!!.dia("2026-12-03")

        assertEquals(TipoDiaPortal.TURNO, dia.tipo)
        assertEquals(11 * 60 + 59, dia.inicioMin)
        assertEquals(19 * 60 + 59, dia.fimMin)
        assertEquals(8 * 60, dia.duracaoMin)
    }

    @Test
    fun `Rest e folga FFERIAS e codigo e noturno da 8 horas`() {
        val leitura = lerPlanetePocket(dezembro)!!

        assertEquals(TipoDiaPortal.FOLGA, leitura.dia("2026-12-01").tipo)
        assertEquals("FFERIAS", leitura.dia("2026-12-04").codigo)
        assertEquals(8 * 60, leitura.dia("2026-12-05").duracaoMin)
    }

    @Test
    fun `dezembro numa pagina de janeiro e do ano anterior`() {
        val janeiro = pagina(
            "janeiro de 2027",
            botao("31 de dezembro", "31", "13:00\n21:00"),
            botao("1 de janeiro", "01", "Rest")
        )
        val leitura = lerPlanetePocket(janeiro)!!

        assertEquals(LocalDate.of(2026, 12, 31), leitura.dias.first().data)
        assertEquals(LocalDate.of(2027, 1, 1), leitura.dias.last().data)
    }
}
