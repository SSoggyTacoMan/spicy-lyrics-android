package com.tx24.spicyplayer.lyrics.spicy.romanization

import org.junit.Assert.assertEquals
import org.junit.Test

/** Outputs of the `greek-transliteration` package, which [GreekRomanizer] must match, odd ones included. */
class GreekRomanizerTest {
    private val cases = listOf(
        "Θεσσαλονίκη" to "Thessalonikē",
        "ουρανούς" to "ouranoys",
        "Ελλάδα" to "Ellada",
        "άγγελος" to "angelos",
        "ἄγγελος" to "angelos",
        "ῥήτωρ" to "rhētōr",
        "Ῥόδος" to "Rhodos",
        "Πύρρος" to "Pyrrhos",
        "ΠΥΡΡΟΣ" to "PYRRHROS",
        "προϊόν" to "proion",
        "Ευρώπη" to "Eyrōpē",
        "ΕΥΡΩΠΗ" to "EURŌPĒ",
        "ΑΓΓΕΛΟΣ" to "ANGELOS",
        "ψυχή μου" to "psychē mou",
        "Ἑλλάς" to "hEllas",
        "ἐγκώμιον" to "enkōmion",
        "λόγχη" to "lonchē",
        "σφίγξ" to "sphinx",
        "υιός" to "uios",
        "ΑΥΤΟ" to "AUTO",
        "καλημέρα κόσμε" to "kalēmera kosme",
    )

    @Test fun latinBesideGreekStaysAsWritten() {
        assertEquals("a café", GreekRomanizer.romanize("α café"))
        assertEquals("a CHiCO", GreekRomanizer.romanize("α CHiCO"))
    }

    @Test fun capitalsWrittenWithTwoLettersKeepOne() {
        assertEquals("Phōs", GreekRomanizer.romanize("Φως"))
        assertEquals("Thea", GreekRomanizer.romanize("Θεα"))
    }

    @Test fun matchesThePackage() {
        for ((greek, latin) in cases) assertEquals(greek, latin, GreekRomanizer.romanize(greek))
    }
}
