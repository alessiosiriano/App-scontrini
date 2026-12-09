package io.github.alessiosiriano.scontrini.lab

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NameCheckTest {
    @Test
    fun `abbreviations are read as the start of longer words`() {
        assertTrue(NameCheck.isConsistent("LENT.GIGANTI VVERDEB", "Lenticchie giganti Valle Verde"))
        assertTrue(NameCheck.isConsistent("MOZZ.FDL", "Mozzarella fior di latte"))
        assertTrue(NameCheck.isConsistent("LAT.PS GRAN 1L", "Latte parzialmente scremato Granarolo 1 L"))
        assertTrue(NameCheck.isConsistent("MOZZARELLA S.LUCIA 125G", "Mozzarella Santa Lucia 125 g"))
    }

    @Test
    fun `a letter misread by the reader is tolerated in longer words`() {
        assertTrue(NameCheck.isConsistent("MOZZARFLLA", "Mozzarella"))
    }

    @Test
    fun `an invented product is thrown away`() {
        assertFalse(NameCheck.isConsistent("LENT.GIGANTI", "Fagioli borlotti"))
        assertFalse(NameCheck.isConsistent("DET.PIATTI", "Detersivo piatti Svelto limone"))
    }

    @Test
    fun `numbers of the line must stay in the name`() {
        assertFalse(NameCheck.isConsistent("ACQUA NAT 1,5L", "Acqua naturale"))
        assertTrue(NameCheck.isConsistent("ACQUA NAT 1,5L", "Acqua naturale 1,5 L"))
    }

    @Test
    fun `digits misread inside a word are no number, numbers keep their groups`() {
        assertTrue(NameCheck.isConsistent("M0ZZ.FDL", "Mozzarella fior di latte"))
        assertTrue(NameCheck.isConsistent("ACQ.NAT 6X1,5L", "Acqua naturale 6 x 1,5 L"))
        assertFalse(NameCheck.isConsistent("ACQ.NAT 5L", "Acqua naturale 500 ml"))
    }

    @Test
    fun `a short invented word is not a joining word`() {
        assertFalse(NameCheck.isConsistent("BISC.FROLL", "Biscotti frollini bio"))
        assertTrue(NameCheck.isConsistent("PASSATA POM", "Passata di pomodoro"))
    }

    @Test
    fun `an empty name is never consistent`() {
        assertFalse(NameCheck.isConsistent("PANE", " . "))
    }
}
