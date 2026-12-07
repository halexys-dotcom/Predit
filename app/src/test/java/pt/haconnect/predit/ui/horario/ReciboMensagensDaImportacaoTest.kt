package pt.haconnect.predit.ui.horario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 3.0.1-C: a mensagem da importação e os avisos do parser pertencem ao mês em que nasceram.
 *
 * O caso do ticket: "Recibo de Abril 2024 (…) importado." continuava à vista em Julho e Agosto de
 * 2026, porque a mensagem e os avisos viviam em duas flows sem mês nenhum e nada as limpava ao
 * navegar. Agora são um só valor com a chave do mês, e "ainda vale?" é esta comparação
 * ([mensagensQueAindaValem]).
 *
 * Não é um teste do ViewModel: construí-lo num teste de JVM pediria `viewModelScope` e os
 * repositórios do Room. A regra que o `moverMes` aplica ao limpar é a mesma que está aqui fixada —
 * nenhuma mensagem atravessa a mudança de mês.
 */
class ReciboMensagensDaImportacaoTest {

    /** O que ficou escrito depois de importar uma folha dupla de Julho de 2026. */
    private val julho2026 = MensagensDaImportacao(
        anoMes = "2026-07",
        mensagem = "Recibo de Julho 2026 (Cegid) importado.",
        avisos = listOf("Juntei 2 folhas de julho 2026 (Original + Duplicado).")
    )

    /** No mês dela, a mensagem e os avisos aparecem como foram escritos. */
    @Test
    fun `no mes da mensagem ela aparece com os avisos`() {
        val mensagens = mensagensQueAindaValem(julho2026, "2026-07")

        assertEquals("Recibo de Julho 2026 (Cegid) importado.", mensagens?.mensagem)
        assertEquals(
            listOf("Juntei 2 folhas de julho 2026 (Original + Duplicado)."),
            mensagens?.avisos
        )
    }

    /**
     * Mudou o mês: nem a mensagem nem os avisos ficam. É o "Recibo de Abril 2024 (…) importado."
     * que se lia em Julho e Agosto de 2026 — e os avisos do parser iam atrás dela.
     */
    @Test
    fun `noutro mes a mensagem e os avisos desaparecem`() {
        assertNull(mensagensQueAindaValem(julho2026, "2026-08"))
        assertNull(mensagensQueAindaValem(julho2026, "2026-06"))
        // O caso do ticket, ao pé da letra: uma mensagem de Abril de 2024 vista em 2026.
        val abril2024 = MensagensDaImportacao("2024-04", "Recibo de Abril 2024 (Cegid) importado.")
        assertNull(mensagensQueAindaValem(abril2024, "2026-07"))
        assertNull(mensagensQueAindaValem(abril2024, "2026-08"))
    }

    /** Sem nada registado não há o que mostrar (o mês que nunca viu uma importação). */
    @Test
    fun `sem mensagens nao ha nada para mostrar`() {
        assertNull(mensagensQueAindaValem(null, "2026-07"))
        assertNull(mensagensQueAindaValem(null, "2024-04"))
    }
}
