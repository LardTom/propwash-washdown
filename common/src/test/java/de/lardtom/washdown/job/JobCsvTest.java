package de.lardtom.washdown.job;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobCsvTest {
    @Test
    void plainTextStaysPlain() {
        assertEquals("Fassade Nord", JobCsv.text("Fassade Nord"));
        assertEquals("", JobCsv.text(null));
    }

    @Test
    void separatorsQuotesAndLineBreaksAreQuoted() {
        assertEquals("\"a,b\"", JobCsv.text("a,b"));
        assertEquals("\"a;b\"", JobCsv.text("a;b"));
        assertEquals("\"sag \"\"hallo\"\"\"", JobCsv.text("sag \"hallo\""));
        assertEquals("\"a\nb\"", JobCsv.text("a\nb"));
        assertEquals("\"a\rb\"", JobCsv.text("a\rb"));
    }

    @Test
    void formulaPrefixesAreDefused() {
        for (String bad : new String[]{"=1+1", "+1", "-1", "@SUM(A1)", "\tx", "\rx"}) {
            String out = JobCsv.text(bad);
            assertTrue(out.startsWith("\"'"), bad + " -> " + out);
        }
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\")\"", JobCsv.text("=HYPERLINK(\"http://x\")"));
        assertEquals("\"'a\"", JobCsv.text("'a"));
    }

    @Test
    void numbersUseADotAndNoFormulaPrefix() {
        assertEquals("2.50", JobCsv.number(2.5, 2));
        assertEquals("1234.6", JobCsv.number(1234.56, 1));
        assertEquals("", JobCsv.number(Double.NaN, 1));
    }

    @Test
    void lineHasOneFieldPerHeaderColumn() {
        JobStats.Summary s = new JobStats.Summary(83.25, 0.953, 21.7, 2.61, 0.34, 1200, 0.42, 1, 0, 2, 3.5, 1);
        String line = JobCsv.line("2026-11-30T17:00:00Z", "Lard_Tom", "=Wand, Süd", "target", 812, s, "WD-4 #1", -3);
        assertEquals(JobCsv.HEADER.split(",").length, split(line).length, line);
        assertTrue(line.contains("\"'=Wand, Süd\""), line);
        assertTrue(line.contains(",812,83.3,95.3,21.7,2.61,0.34,0.42,1,0,2,3.5,1,"), line);
        assertFalse(line.contains("\n"));
        assertTrue(line.endsWith(",\"WD-4 #1\",-3") || line.endsWith(",WD-4 #1,-3"), line);
    }

    @Test
    void headerIsWrittenOnceForNewAndOldFiles() {
        String oldHeader = "date,player,job,end,score,time_s,coverage_pct,water_l,dist_mean_m,dist_std_m,drift_max_m,wall_contacts,crashes,"
                + "stage_changes_near_wall,a_mode_s,hose_loops,drone";
        String oldFile = oldHeader + "\n2026-11-30T17:00:00Z,Lard_Tom,Wand,target,812,83.3,95.3,21.7,2.61,0.34,0.42,1,0,2,3.5,1,WD-4 #1\n";
        assertTrue(JobCsv.needsHeader(""));
        assertTrue(JobCsv.needsHeader(oldFile));
        String upgraded = oldFile + JobCsv.HEADER + "\n" + "2026-11-30T18:00:00Z,Lard_Tom,Wand,target,800,80.0,95.0,20.0,2.5,0.3,0.4,0,0,0,0.0,0,WD-4 #1,4\n";
        assertFalse(JobCsv.needsHeader(upgraded));
        assertFalse(JobCsv.needsHeader(upgraded.replace("\n", "\r\n")));
        assertFalse(JobCsv.needsHeader(JobCsv.HEADER + "\n"));
        assertEquals(oldHeader + ",cleaning_speed", JobCsv.HEADER);
    }

    private static String[] split(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out.toArray(new String[0]);
    }
}
