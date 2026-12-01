package de.lardtom.washdown.job;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobNamesTest {
    @Test
    void keepsLettersUmlautsDigitsSpaceUnderscoreAndDash() {
        assertEquals("Fassade Süd_2-Ost ß", JobNames.sanitize("Fassade Süd_2-Ost ß"));
        assertEquals("ÄÖÜäöü", JobNames.sanitize("ÄÖÜäöü"));
    }

    @Test
    void stripsEverythingElse() {
        assertEquals("etcpasswd", JobNames.sanitize("../etc/passwd"));
        assertEquals("ab", JobNames.sanitize("a\u0000b"));
        assertEquals("cWandr", JobNames.sanitize("§cWand§r"));
        assertEquals("Test", JobNames.sanitize("Test😀"));
        assertEquals("script", JobNames.sanitize("<script>"));
        assertEquals("1", JobNames.sanitize("=1"));
        assertEquals("", JobNames.sanitize("   "));
        assertEquals("", JobNames.sanitize(null));
        assertEquals("mega", JobNames.sanitize("Ωmega"));
    }

    @Test
    void collapsesWhitespaceAndTrims() {
        assertEquals("Nord Wand", JobNames.sanitize("  Nord \t\n  Wand  "));
        assertEquals("a b", JobNames.sanitize("a b"));
    }

    @Test
    void cutsAtThirtyTwoCharacters() {
        String raw = "a".repeat(40);
        assertEquals(JobNames.MAX_LENGTH, JobNames.sanitize(raw).length());
        String spaced = "a".repeat(31) + " bcd";
        String clean = JobNames.sanitize(spaced);
        assertTrue(clean.length() <= JobNames.MAX_LENGTH, clean);
        assertFalse(clean.endsWith(" "));
    }

    @Test
    void validAndKey() {
        assertTrue(JobNames.valid("Halle 3"));
        assertFalse(JobNames.valid(" Halle"));
        assertFalse(JobNames.valid("Halle/3"));
        assertFalse(JobNames.valid(""));
        assertEquals(JobNames.key("Fassade NORD"), JobNames.key("fassade nord"));
        assertEquals("süd", JobNames.key("SÜD"));
    }
}
