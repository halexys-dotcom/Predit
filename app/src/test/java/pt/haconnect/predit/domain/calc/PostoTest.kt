package pt.haconnect.predit.domain.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostoTest {

    @Test
    fun `1 - abrevia CC ES para CC`() {
        assertEquals("CC", abreviarPosto("CC ES"))
    }

    @Test
    fun `2 - abrevia CC Emb ES para CC`() {
        assertEquals("CC", abreviarPosto("CC Emb ES"))
    }

    @Test
    fun `3 - abrevia StaffCrPr ES para Staff`() {
        assertEquals("Staff", abreviarPosto("StaffCrPr ES"))
    }

    @Test
    fun `4 - abrevia Figo Maduro ES para FiGO M`() {
        assertEquals("FiGO M", abreviarPosto("Figo Maduro ES"))
    }

    @Test
    fun `5 - fallback para posto desconhecido`() {
        assertEquals("Posto", abreviarPosto("Posto Desconhecido ES"))
    }

    @Test
    fun `6 - posto nulo ou vazio retorna null`() {
        assertNull(abreviarPosto(null))
        assertNull(abreviarPosto(""))
        assertNull(abreviarPosto("   "))
    }

    @Test
    fun `7 - normaliza LIS CC - ES para CC ES`() {
        assertEquals("CC ES", normalizarPosto("LIS CC - ES"))
    }

    @Test
    fun `8 - normaliza LIS P1 - ES para P1 ES`() {
        assertEquals("P1 ES", normalizarPosto("LIS P1 - ES"))
    }

    @Test
    fun `9 - o posto que a pagina do portal ja traz limpo fica igual`() {
        assertEquals("CC ES", normalizarPosto("CC ES"))
    }

    @Test
    fun `10 - o StaffCrPr ES nao tem aeroporto nem hifenes para tirar`() {
        assertEquals("StaffCrPr ES", normalizarPosto("StaffCrPr ES"))
    }

    @Test
    fun `11 - posto vazio continua vazio`() {
        assertEquals("", normalizarPosto(""))
        assertEquals("", normalizarPosto("   "))
        assertEquals("", normalizarPosto(null))
    }

    @Test
    fun `12 - o chip do calendario mostra o posto e nao o aeroporto`() {
        // Era este o defeito: o chip caía na primeira palavra do posto e mostrava LIS.
        assertEquals("CC", abreviarPosto("LIS CC - ES"))
        assertEquals("P1", abreviarPosto("LIS P1 - ES"))
        // O posto composto do mapa antigo continua a ser reconhecido pelo texto original.
        assertEquals("TTA", abreviarPosto("LIS TAP TTA ES"))
    }

    @Test
    fun `13 - o hifen e o que distingue o aeroporto do posto`() {
        // O PDF escreve `AEROPORTO POSTO - ZONA`; o aeroporto sai e os hífenes também.
        assertEquals("PMR CE", normalizarPosto("LIS PMR - CE"))
        assertEquals("GOC ES", normalizarPosto("LIS GOC - ES"))
        assertEquals("StaffCrPr ES", normalizarPosto("LIS StaffCrPr - ES"))
        assertEquals("TAP TTA ES", normalizarPosto("LIS TAP TTA - ES"))
    }

    @Test
    fun `14 - sem hifen o posto fica como esta`() {
        // A página do portal não tem hífenes: `PMR CE` é o posto e `LIS TAP TTA ES` é o do mapa.
        assertEquals("PMR CE", normalizarPosto("PMR CE"))
        assertEquals("LIS TAP TTA ES", normalizarPosto("LIS TAP TTA ES"))
        // E o chip do portal antigo continua a ser o TTA do mapa.
        assertEquals("PMR", abreviarPosto("PMR CE"))
        assertEquals("TTA", abreviarPosto("LIS TAP TTA ES"))
    }
}
