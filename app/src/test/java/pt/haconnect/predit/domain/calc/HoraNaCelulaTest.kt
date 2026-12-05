package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.haconnect.predit.domain.model.Ausencia
import pt.haconnect.predit.domain.model.CategoriaTurno
import pt.haconnect.predit.domain.model.DiaReal
import pt.haconnect.predit.domain.model.TipoTurno

/**
 * A hora de entrada que a célula do calendário mostra por baixo do chip (fase 5, rondas 7 e 8).
 *
 * Três famílias de regras, por esta ordem: a hora é a do **registo real** quando ele tem horas, a
 * do **turno efetivo** quando não há registo (ou o registo é de 0/0), e **nada** nos dias que não
 * são de trabalho — folga, férias, baixa, feriado, ausência efetiva ou registo real de categoria
 * que não é trabalho.
 *
 * O formato é "HH:mm", sem segundos e com o zero à esquerda, como o resto da app.
 */
class HoraNaCelulaTest {

    private fun turno(
        inicioMin: Int,
        categoria: CategoriaTurno = CategoriaTurno.TRABALHO,
        fimMin: Int = (inicioMin + 480) % MINUTOS_POR_DIA
    ) = TipoTurno(
        id = 1,
        nome = "Trabalho",
        abreviatura = "T",
        cor = 0,
        inicioMin = inicioMin,
        fimMin = fimMin,
        categoria = categoria
    )

    /** Um registo real (linha de `dia_real`): as horas que o utilizador gravou nesse dia. */
    private fun registo(
        inicioMin: Int,
        fimMin: Int,
        tipoTurnoId: Long? = null,
        pausaMin: Int = 0
    ) = DiaReal(
        data = 0L,
        tipoTurnoId = tipoTurnoId,
        inicioMin = inicioMin,
        fimMin = fimMin,
        pausaMin = pausaMin
    )

    private val ferias = Ausencia(id = 1, tipoTurnoId = 9, dataInicio = 0L, dataFim = 0L)

    // --- o turno efetivo, quando não há registo real -------------------------------------------

    @Test
    fun `trabalho mostra a hora de entrada`() {
        assertEquals("13:00", horaDeEntradaNaCelula(turno(780)))
    }

    @Test
    fun `turno que comeca a meia noite`() {
        assertEquals("00:00", horaDeEntradaNaCelula(turno(0)))
    }

    @Test
    fun `minutos abaixo de dez levam zero a esquerda`() {
        assertEquals("00:05", horaDeEntradaNaCelula(turno(5)))
        assertEquals("08:07", horaDeEntradaNaCelula(turno(487)))
    }

    @Test
    fun `ultimo minuto do dia`() {
        assertEquals("23:59", horaDeEntradaNaCelula(turno(1439)))
    }

    @Test
    fun `turno da noite que atravessa a meia noite mostra a entrada`() {
        // 16:00-07:00 do dia seguinte: a célula mostra a entrada, não a saída.
        assertEquals("16:00", horaDeEntradaNaCelula(turno(960, fimMin = 420)))
    }

    @Test
    fun `nao tem segundos`() {
        val texto = horaDeEntradaNaCelula(turno(780))

        assertEquals(5, texto?.length)
        assertTrue(texto!!, texto.matches(Regex("\\d{2}:\\d{2}")))
    }

    // --- o registo real manda sobre o tipo ------------------------------------------------------

    @Test
    fun `registo real com hora sobrepoe o tipo`() {
        // Dia 5 de dezembro: o tipo "Turno" é 13:00-21:00 e o registo real 12:00-20:00. A célula
        // passa a dizer 12:00, como o cartão "Registo real" do detalhe.
        assertEquals(
            "12:00",
            horaDeEntradaNaCelula(
                tipoEfetivo = turno(780, fimMin = 1260),
                diaReal = registo(720, 1200)
            )
        )
    }

    @Test
    fun `registo real com pausa nao muda a entrada`() {
        assertEquals(
            "12:00",
            horaDeEntradaNaCelula(turno(780), registo(720, 1200, pausaMin = 60))
        )
    }

    @Test
    fun `registo real a meia noite mostra zero zero`() {
        assertEquals("00:00", horaDeEntradaNaCelula(turno(780), registo(0, 480)))
    }

    @Test
    fun `registo real que atravessa a meia noite mostra a entrada`() {
        assertEquals("22:00", horaDeEntradaNaCelula(turno(780), registo(1320, 360)))
    }

    @Test
    fun `registo real sem horas cai para o tipo`() {
        // 0/0 é a linha de um dia sem jornada (o que a importação e o estimador tratam como zero).
        assertEquals("13:00", horaDeEntradaNaCelula(turno(780), registo(0, 0)))
    }

    @Test
    fun `sem registo real usa o tipo`() {
        assertEquals("13:00", horaDeEntradaNaCelula(turno(780), diaReal = null))
    }

    @Test
    fun `registo real de categoria de trabalho mostra a hora dele`() {
        assertEquals(
            "12:00",
            horaDeEntradaNaCelula(
                tipoEfetivo = turno(780),
                diaReal = registo(720, 1200, tipoTurnoId = 1),
                categoriaDoRegistoReal = CategoriaTurno.TRABALHO
            )
        )
    }

    @Test
    fun `registo real de categoria que nao e trabalho nao mostra hora`() {
        assertNull(
            horaDeEntradaNaCelula(
                tipoEfetivo = turno(780),
                diaReal = registo(720, 1200, tipoTurnoId = 9),
                categoriaDoRegistoReal = CategoriaTurno.FERIAS
            )
        )
    }

    // --- dias que não levam segunda linha -------------------------------------------------------

    @Test
    fun `folga nao mostra hora`() {
        assertNull(horaDeEntradaNaCelula(turno(0, categoria = CategoriaTurno.FOLGA)))
    }

    @Test
    fun `ferias nao mostram hora`() {
        assertNull(horaDeEntradaNaCelula(turno(0, categoria = CategoriaTurno.FERIAS)))
    }

    @Test
    fun `baixa nao mostra hora`() {
        assertNull(horaDeEntradaNaCelula(turno(0, categoria = CategoriaTurno.BAIXA)))
    }

    @Test
    fun `feriado nao mostra hora`() {
        assertNull(horaDeEntradaNaCelula(turno(0, categoria = CategoriaTurno.FERIADO)))
    }

    @Test
    fun `dia sem turno efetivo nao mostra hora`() {
        assertNull(horaDeEntradaNaCelula(null))
    }

    @Test
    fun `ausencia efectiva corta a hora mesmo com registo real`() {
        assertNull(
            horaDeEntradaNaCelula(
                tipoEfetivo = turno(780),
                diaReal = registo(720, 1200),
                ausenciaEfetiva = ferias
            )
        )
    }

    @Test
    fun `ausencia efectiva corta a hora mesmo sem registo real`() {
        assertNull(horaDeEntradaNaCelula(turno(780), ausenciaEfetiva = ferias))
    }

    @Test
    fun `uma folga nunca ganha hora por ter registo real`() {
        assertNull(
            horaDeEntradaNaCelula(
                tipoEfetivo = turno(0, categoria = CategoriaTurno.FOLGA),
                diaReal = registo(720, 1200)
            )
        )
    }
}
