package pt.haconnect.predit.ui.horario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.calc.JORNADA_CICLO_MINUTOS
import pt.haconnect.predit.domain.calc.JORNADA_MENSAL_MINUTOS
import pt.haconnect.predit.domain.calc.calcularCiclo
import pt.haconnect.predit.domain.calc.mesesDoCiclo

/**
 * A regra do estado vazio da Conferência ([conferenciaSemRegistos]), 2026-12-05.
 *
 * O caso que a trouxe: "1º Semestre 2027", ainda por começar, mostrava "Sem registos neste
 * semestre" **e** o painel de totais com Real total 00:00, Jornada ciclo 1039:54, Extras pagos
 * +00:00 e Saldo final −1039:54 (provisório). O −1039:54 era a jornada do ciclo inteira contra zero
 * horas registadas: um défice que não corresponde a nada. Sem horas no ciclo, não há painel.
 *
 * Os meses vêm do motor ([calcularCiclo]) e não de `MesCalculado` montado à mão, para o teste usar
 * a mesma forma de dados que o ecrã recebe — como no `JornadaTest`.
 */
class ConferenciaSemRegistosTest {

    /** Semestre por começar: seis meses a zero → fica a mensagem e o atalho, sem painel. */
    @Test
    fun `semestre sem horas reais esconde o painel de totais`() {
        val res = calcularCiclo(emptyMap(), mesesDoCiclo(2027, 1))

        assertTrue(conferenciaSemRegistos(res.meses, EstadoCiclo.ATIVO))
        // O painel que se escondia dizia −1039:54 (o ciclo inteiro) contra zero horas reais.
        assertEquals(-JORNADA_CICLO_MINUTOS, res.saldoFinalMinutos)
    }

    /** Um único mês com horas chega para o painel voltar (é ele que dá sentido às contas). */
    @Test
    fun `um mes com horas mostra o painel de totais`() {
        val res = calcularCiclo(
            mapOf("2027-01" to JORNADA_MENSAL_MINUTOS),
            mesesDoCiclo(2027, 1)
        )

        assertFalse(conferenciaSemRegistos(res.meses, EstadoCiclo.ATIVO))
    }

    /** Bastam uns minutos num mês para haver o que conferir — o corte é em zero, não num mínimo. */
    @Test
    fun `uns minutos num mes ja contam como registos`() {
        val res = calcularCiclo(mapOf("2027-03" to 30), mesesDoCiclo(2027, 1))

        assertFalse(conferenciaSemRegistos(res.meses, EstadoCiclo.ATIVO))
    }

    /**
     * Ciclo **fechado** continua a mostrar os totais, mesmo com os meses a zero: os números são o
     * registo histórico do fecho, não uma projeção, e é o único sítio onde esse fecho se relê.
     */
    @Test
    fun `ciclo fechado mostra os totais mesmo com os meses a zero`() {
        val res = calcularCiclo(emptyMap(), mesesDoCiclo(2026, 1))

        assertFalse(conferenciaSemRegistos(res.meses, EstadoCiclo.FECHADO))
    }

    /** Antes de os dados chegarem a lista vem vazia: também não há nada para somar. */
    @Test
    fun `lista de meses vazia esconde o painel`() {
        assertTrue(conferenciaSemRegistos(emptyList(), EstadoCiclo.ATIVO))
    }
}
