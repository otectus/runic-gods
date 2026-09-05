package com.otectus.runic_gods.encounter;

import com.otectus.runic_gods.boss.ability.profile.ArcanaSequenceTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nyxara's cast table is read, never rolled: the shipped table has to parse into
 * rows of three known schools and cycle in the same order every fight.
 */
class ArcanaSequenceTableTest {

    @Test
    void theDefaultTableParsesIntoRowsOfThreeSchools() {
        List<List<String>> table = ArcanaSequenceTable.parse(ArcanaSequenceTable.DEFAULT_TABLE);

        assertEquals(4, table.size(), "the default table lost a row: " + table);
        for (List<String> row : table) {
            assertEquals(ArcanaSequenceTable.ROW_LENGTH, row.size(), "short row: " + row);
            assertTrue(ArcanaSequenceTable.SCHOOLS.containsAll(row), "unknown school in " + row);
        }
        assertEquals(List.of("bolt", "orb", "rift"), table.get(0));
    }

    @Test
    void malformedRowsAreDroppedAndAnEmptyTableFallsBack() {
        List<List<String>> table = ArcanaSequenceTable.parse("bolt,orb;rift,bolt,orb;nonsense");

        assertEquals(1, table.size(), "a malformed row survived: " + table);
        assertEquals(List.of("rift", "bolt", "orb"), table.get(0));
        assertEquals(ArcanaSequenceTable.parse(ArcanaSequenceTable.DEFAULT_TABLE),
                ArcanaSequenceTable.parse("nothing here"),
                "a table with no usable row did not fall back to the default");
    }

    @Test
    void rowsCycleDeterministically() {
        List<List<String>> table = ArcanaSequenceTable.parse(ArcanaSequenceTable.DEFAULT_TABLE);

        for (int index = 0; index < table.size() * 3; index++) {
            assertEquals(table.get(index % table.size()), ArcanaSequenceTable.row(table, index),
                    "the cycle wandered at index " + index);
        }
        assertEquals(ArcanaSequenceTable.row(table, 0), ArcanaSequenceTable.row(table, table.size()),
                "the cycle did not wrap onto its first row");
    }
}
