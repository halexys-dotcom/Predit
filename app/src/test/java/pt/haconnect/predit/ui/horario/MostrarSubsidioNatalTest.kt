package pt.haconnect.predit.ui.horario

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A regra de desenho do subsídio de Natal ([mostrarSubsidioNatal]), 2026-12-05.
 *
 * Mesma mecânica da linha das férias ([mostrarSubsidioFerias]): o subsídio é um valor fixo anual e a
 * linha não pode continuar a mostrar um valor a quem já o recebeu. O caso que a trouxe: em 2026 o
 * Natal foi pago em **novembro** — 758,65 €, a antecipação do Despacho n.º 12523-A/2026 — e em
 * dezembro a app voltava a estimar os 689,02 € do direito do ano, inflacionando a linha, a SS e o
 * IRS autónomo do mês. O que decide é o que já foi pago no ano ([natalJaPagoMil], a soma do NATAL
 * gravado nos meses anteriores) e a estimativa do motor ([natalEstimadoMil]), que vem a 0,00 quando
 * o pago cobre o direito ([pt.haconnect.predit.domain.calc.subsidioNatalLiquidado]).
 */
class MostrarSubsidioNatalTest {

    /** O direito do ano no caso de dezembro de 2026, em 1/10000 €: 689,02 €. */
    private val direitoDoAno = 6_890_235L

    /** O que o recibo de novembro de 2026 trouxe no R31 Natal, em 1/10000 €: 758,65 €. */
    private val pagoEmNovembro = 7_586_500L

    /** Fora de dezembro a linha do Natal não se desenha, haja ou não pagamento ou valor. */
    @Test
    fun `fora de dezembro a linha nao se desenha`() {
        assertFalse(
            mostrarSubsidioNatal(
                ehDezembro = false,
                natalMil = 0L,
                natalJaPagoMil = 0L,
                natalEstimadoMil = direitoDoAno
            )
        )
        // Novembro de 2026: o valor do recibo aparece pela rede de segurança do ecrã, não por aqui.
        assertFalse(
            mostrarSubsidioNatal(
                ehDezembro = false,
                natalMil = 758_650L,
                natalJaPagoMil = 0L,
                natalEstimadoMil = 0L
            )
        )
    }

    /** Nada pago no ano: dezembro mostra o direito, a zero ou não, como antes desta regra. */
    @Test
    fun `sem Natal pago no ano dezembro mostra a linha`() {
        assertTrue(
            mostrarSubsidioNatal(
                ehDezembro = true,
                natalMil = 0L,
                natalJaPagoMil = 0L,
                natalEstimadoMil = direitoDoAno
            )
        )
        // Sem data de admissão não há direito (0,00): a linha continua a desenhar-se, como sempre.
        assertTrue(
            mostrarSubsidioNatal(
                ehDezembro = true,
                natalMil = 0L,
                natalJaPagoMil = 0L,
                natalEstimadoMil = 0L
            )
        )
    }

    /** O recibo do mês traz o Natal (PDF, gravado ou escrito à mão): mostra-se sempre. */
    @Test
    fun `Natal que vem no recibo do mes mostra-se sempre`() {
        assertTrue(
            mostrarSubsidioNatal(
                ehDezembro = true,
                natalMil = 500_000L,
                natalJaPagoMil = pagoEmNovembro,
                natalEstimadoMil = 500_000L
            )
        )
    }

    /**
     * O caso do Hugo: pago em novembro mais do que o direito do ano, o estimado é 0,00 e a linha
     * desaparece do Recibo de dezembro.
     */
    @Test
    fun `Natal pago em novembro esconde a linha em dezembro`() {
        assertFalse(
            mostrarSubsidioNatal(
                ehDezembro = true,
                natalMil = 0L,
                natalJaPagoMil = pagoEmNovembro,
                natalEstimadoMil = 0L
            )
        )
    }

    /** Pago só parte: ainda há algo a receber e a linha mostra o remanescente. */
    @Test
    fun `pagamento parcial mostra o que falta`() {
        assertTrue(
            mostrarSubsidioNatal(
                ehDezembro = true,
                natalMil = 0L,
                natalJaPagoMil = 3_000_000L,
                natalEstimadoMil = 3_890_235L   // 689,02 − 300,00 = 389,02 €
            )
        )
    }
}
