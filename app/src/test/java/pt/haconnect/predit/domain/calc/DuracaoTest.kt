package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    // O editor do dia recusa a pausa maior do que o tempo de trabalho: 60 min de pausa num dia de
    // 08:00 às 08:30 não é um dia de trabalho, é um engano de escrita, e o dia não se grava.
    @Test fun `pausa de 60 num dia de 08h00 as 08h30 e recusada`() {
        assertTrue(pausaMaiorDoQueOTrabalho(8 * 60, 8 * 60 + 30, 60))
    }

    @Test fun `pausa de 30 num dia de 08h00 as 16h00 e aceite`() {
        assertFalse(pausaMaiorDoQueOTrabalho(8 * 60, 16 * 60, 30))
    }

    // Pausa igual à presença passa: o dia vale zero horas, como um dia de 00:00-00:00. Só o que é
    // maior do que o tempo de trabalho é recusado.
    @Test fun `pausa igual a presenca e aceite e vale zero`() {
        assertFalse(pausaMaiorDoQueOTrabalho(8 * 60, 8 * 60 + 30, 30))
        assertEquals(0, duracaoMinutos(8 * 60, 8 * 60 + 30, 30))
    }

    // A presença dá a volta ao dia: num turno da noite a pausa compara-se com as horas todas.
    @Test fun `pausa de 15h num turno de 16h00 as 07h00 e recusada`() {
        assertEquals(900, presencaMinutos(16 * 60, 7 * 60))
        assertTrue(pausaMaiorDoQueOTrabalho(16 * 60, 7 * 60, 901))
        assertFalse(pausaMaiorDoQueOTrabalho(16 * 60, 7 * 60, 900))
    }
}
