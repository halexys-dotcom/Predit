package pt.haconnect.predit.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.0.1-B: o que a semente do catálogo liga à conferência.
 *
 * A lista saiu do `PreditApplication` para [RUBRICAS_INICIAIS] exatamente para isto: o `Application`
 * é Android e não corre em JUnit, e a flag não tem ecrã (a Fase 8.3 nunca chegou) — é aqui que se
 * fixa, sem base de dados, que o subsídio de férias, o de Natal e os dois "Outros" entram ligados.
 *
 * O caso que a trouxe: numa instalação nova o subsídio de férias importado de julho/2026 (827,62 €)
 * e o "Outros" do R118 (0,13 €) apareciam esbatidos, com "não conferida" e o campo do real
 * bloqueado.
 */
class RubricasIniciaisTest {

    private val porCodigo = RUBRICAS_INICIAIS.associateBy { it.codigo }

    @Test
    fun `as quatro rubricas de calendario entram ligadas a conferencia`() {
        for (codigo in RUBRICAS_COM_CONFERENCIA_LIGADA) {
            val rubrica = porCodigo[codigo]
            assertTrue("falta a rubrica $codigo na semente", rubrica != null)
            assertTrue("$codigo devia entrar ligada à conferência", rubrica!!.ativaConferencia)
        }
    }

    /**
     * A lista do UPDATE e a semente têm de dizer o mesmo: se divergirem, uma instalação nova e uma
     * actualização ficavam com catálogos diferentes.
     */
    @Test
    fun `a lista do update e a semente dizem o mesmo`() {
        val ligadasNaSemente = RUBRICAS_INICIAIS.filter { it.ativaConferencia }.map { it.codigo }
        for (codigo in RUBRICAS_COM_CONFERENCIA_LIGADA) {
            assertTrue(
                "$codigo é ligada pelo UPDATE mas não pela semente",
                codigo in ligadasNaSemente
            )
        }
    }

    /** Os acrescimos de noite continuam fora: a app não os estima e o recibo não os traz. */
    @Test
    fun `os acrescimos de noite continuam fora da conferencia`() {
        assertFalse(porCodigo.getValue("ACR_NOT_FER").ativaConferencia)
        assertFalse(porCodigo.getValue("ACR_NOT_DESC").ativaConferencia)
    }

    /** As rubricas do dia-a-dia continuam ligadas — a mudança não tocou nestas. */
    @Test
    fun `o resto do catalogo continua ligado`() {
        for (codigo in listOf("VENC", "HNOT", "SUP_ALIM", "SUP_TRAN", "DESC_FER", "D01", "D02", "D04")) {
            assertTrue("$codigo devia estar ligada", porCodigo.getValue(codigo).ativaConferencia)
        }
    }

    /** O seeder insere por código: uma semente repetida seria um catálogo com linhas a dobrar. */
    @Test
    fun `nao ha codigos nem ordens repetidos`() {
        assertEquals(RUBRICAS_INICIAIS.size, porCodigo.size)
        assertEquals(RUBRICAS_INICIAIS.size, RUBRICAS_INICIAIS.map { it.ordem }.distinct().size)
    }
}
