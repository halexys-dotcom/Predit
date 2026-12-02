package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Test

class DuracaoTest {

    @Test fun `turno de tarde 13h-21h`() {
        assertEquals(480, duracaoMinutos(13 * 60, 21 * 60, 0))
    }

    @Test fun `turno noturno 21h-06h atravessa a meia-noite`() {
        assertEquals(540, duracaoMinutos(21 * 60, 6 * 60, 0))
    }

    @Test fun `turno noturno 22h-06h com 30 min de pausa`() {
        assertEquals(450, duracaoMinutos(22 * 60, 6 * 60, 30))
    }

    @Test fun `turno de manha 06h-14h`() {
        assertEquals(480, duracaoMinutos(6 * 60, 14 * 60, 0))
    }

    @Test fun `folga tem duracao zero`() {
        assertEquals(0, duracaoMinutos(0, 0, 0))
    }

    // Os quatro casos do PDF do colega (inglês, Letter), que o do Hugo nunca trouxe. A duração é
    // sempre (fim − início) mod 1440: é esta a régua do total do rodapé da Escala, do chip e do
    // HNOT/HSUP do estimador. Sem o mod, o 16h-07h dava −9h.

    @Test fun `turno da noite 16h-07h dura 15h`() {
        assertEquals(900, duracaoMinutos(16 * 60, 7 * 60, 0))
    }

    @Test fun `turno da noite 23h-07h dura 8h`() {
        assertEquals(480, duracaoMinutos(23 * 60, 7 * 60, 0))
    }

    @Test fun `turno da manha 07h-15h dura 8h`() {
        assertEquals(480, duracaoMinutos(7 * 60, 15 * 60, 0))
    }

    @Test fun `folga 00h-00h dura zero e nao da a volta ao dia`() {
        assertEquals(0, duracaoMinutos(0, 0, 0))
    }

    // O editor do dia real aceita qualquer inteiro na pausa e só valida as horas: sem isto, um dia
    // de 0 min com 30 de pausa somava −30 ao total do mês (e o chip do calendário já não o via como
    // turno, mas o total e o recibo viam).
    @Test fun `pausa maior do que a presenca nao da duracao negativa`() {
        assertEquals(0, duracaoMinutos(0, 0, 30))
    }
}
