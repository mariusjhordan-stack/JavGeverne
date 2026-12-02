package com.cronos.web.pages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The technical sheet of a watch, set out like the certificate in the box: three numbered groups of rows. Values
 * marked {@code translate} are catalogue words ("Oystersteel", "black") that the dictionaries translate.
 */
public record Specs(String reference, String diameter, List<Group> groups) {
    public record Row(String label, String value, boolean translate, String swatch) { }

    public record Group(String title, List<Row> rows) { }

    /** Dial colours as swatches (the same tones the 3D models use). */
    private static final Map<String, String> DIALS = Map.ofEntries(
            Map.entry("black", "#0c0d10"), Map.entry("blue", "#12315f"), Map.entry("white", "#f1f0ea"), Map.entry("silver", "#d5d6d8"),
            Map.entry("green", "#123c2c"), Map.entry("grey", "#4a4d52"), Map.entry("brown", "#4a2c1b"), Map.entry("cream", "#eadfc6"),
            Map.entry("red", "#6d1420"), Map.entry("turquoise", "#3f9c9a"), Map.entry("salmon", "#d9a189"), Map.entry("orange", "#c4571c"),
            Map.entry("purple", "#3b2350"), Map.entry("champagne", "#d8bf8c"), Map.entry("yellow", "#d9a520"), Map.entry("pink", "#dfb0b4"));
    private static final Pattern ABSENT = Pattern.compile("^(n/?a|-|—|none)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern METRES = Pattern.compile("^\\s*\\d+(\\.\\d+)?\\s*m\\s*$", Pattern.CASE_INSENSITIVE);

    public boolean isEmpty() {
        return groups.isEmpty() && reference == null;
    }

    public static Specs of(Map<String, Object> p) {
        List<Group> groups = new ArrayList<>();
        String movement = text(p.get("movementType"));
        add(groups, "Movement", Arrays.asList(
                row("Type", movement == null ? null : movement.toLowerCase(Locale.ROOT), true, null),
                row("Power reserve", text(p.get("powerReserve")), true, null)));
        add(groups, "Case", Arrays.asList(
                row("Material", text(p.get("caseMaterial")), true, null),
                row("Diameter", diameter(p.get("caseDiameter")), false, null),
                row("Water resistance", water(text(p.get("waterResistance"))), false, null),
                row("Crystal", text(p.get("crystalType")), true, null)));
        String dial = text(p.get("dialColor"));
        add(groups, "Dial and strap", Arrays.asList(
                row("Dial", dial, true, dial == null ? null : DIALS.get(dial.toLowerCase(Locale.ROOT))),
                row("Strap", text(p.get("strapMaterial")), true, null)));
        return new Specs(text(p.get("referenceNumber")), diameter(p.get("caseDiameter")), groups);
    }

    /** Null when the catalogue has no value, so the row is left out (hence Arrays.asList, which accepts nulls). */
    private static Row row(String label, String value, boolean translate, String swatch) {
        return value == null ? null : new Row(label, value, translate, swatch);
    }

    private static void add(List<Group> groups, String title, List<Row> rows) {
        List<Row> present = rows.stream().filter(java.util.Objects::nonNull).toList();
        if (!present.isEmpty()) groups.add(new Group(title, present));
    }

    private static String text(Object value) {
        if (value == null) return null;
        String text = String.valueOf(value).trim();
        return ABSENT.matcher(text).matches() ? null : text;
    }

    static String diameter(Object value) {
        String text = text(value);
        if (text == null) return null;
        Pattern end = Pattern.compile("\\s*mm$", Pattern.CASE_INSENSITIVE);
        return end.matcher(text).find() ? end.matcher(text).replaceFirst(" mm") : text + " mm";
    }

    /** "200m" → "200 m · 20 bar" (10 metres of water ≈ 1 bar). */
    static String water(String value) {
        if (value == null || !METRES.matcher(value).matches()) return value;
        double metres = Double.parseDouble(value.replaceAll("[^0-9.]", ""));
        if (metres == 0) return value;
        String m = metres == Math.rint(metres) ? String.valueOf((long) metres) : String.valueOf(metres);
        return m + " m · " + Math.round(metres / 10) + " bar";
    }
}
