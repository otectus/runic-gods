package com.otectus.runic_gods.boss.ability.profile;

import java.util.ArrayList;
import java.util.List;

/**
 * Nyxara's cast table: the fixed rows of three schools it works through. Pure,
 * so the parsing and the cycling can be proven without a level - the fight only
 * ever walks the rows in order, it never rolls one.
 */
public final class ArcanaSequenceTable {

    public static final String BOLT = "bolt";
    public static final String ORB = "orb";
    public static final String RIFT = "rift";

    /** The three schools a row may name. */
    public static final List<String> SCHOOLS = List.of(BOLT, ORB, RIFT);

    /** How many casts a row holds. */
    public static final int ROW_LENGTH = 3;

    /** The table shipped with Nyxara, mirrored by {@code nyxara.json}. */
    public static final String DEFAULT_TABLE =
            "bolt,orb,rift;orb,bolt,bolt;rift,bolt,orb;bolt,bolt,rift";

    private ArcanaSequenceTable() {
    }

    /**
     * Splits {@code raw} into rows of three known schools. Rows of any other
     * shape are dropped; a table with nothing left falls back to the default.
     */
    public static List<List<String>> parse(String raw) {
        List<List<String>> rows = new ArrayList<>();
        for (String rawRow : raw.split(";")) {
            List<String> row = new ArrayList<>(ROW_LENGTH);
            for (String cell : rawRow.split(",")) {
                String school = cell.trim().toLowerCase(java.util.Locale.ROOT);
                if (SCHOOLS.contains(school)) {
                    row.add(school);
                }
            }
            if (row.size() == ROW_LENGTH) {
                rows.add(List.copyOf(row));
            }
        }
        return rows.isEmpty() && !DEFAULT_TABLE.equals(raw) ? parse(DEFAULT_TABLE) : List.copyOf(rows);
    }

    /** The row at {@code index}, wrapped, so the cycle never runs off the end. */
    public static List<String> row(List<List<String>> table, int index) {
        if (table.isEmpty()) return parse(DEFAULT_TABLE).get(0);
        return table.get(Math.floorMod(index, table.size()));
    }
}
