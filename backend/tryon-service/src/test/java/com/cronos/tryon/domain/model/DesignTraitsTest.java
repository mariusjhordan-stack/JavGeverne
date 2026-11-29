package com.cronos.tryon.domain.model;

import com.cronos.tryon.domain.exception.TryOnException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DesignTraitsTest {

    static void rejected(Map<String, ?> traits, String key) {
        assertThatThrownBy(() -> DesignTraits.validate(traits))
                .isInstanceOf(TryOnException.class)
                .hasMessageContaining("'" + key + "'")
                .extracting("code").isEqualTo("INVALID_TRAITS");
    }

    static Map<String, Object> one(String key, Object value) {
        Map<String, Object> traits = new HashMap<>();
        traits.put(key, value);
        return traits;
    }

    @Test
    void acceptsEveryKnownTraitAndKeepsTheOrder() {
        Map<String, Object> all = new LinkedHashMap<>();
        all.put("markers", "numerals");
        all.put("hands", "skeleton");
        all.put("bezel", "roman");
        all.put("strap", "mesh");
        all.put("shape", "tonneau");
        for (String colour : List.of("strapColor", "bezelColor", "bezelTop", "bezelBottom", "accent", "gmtHand", "lumeColor",
                "subRing", "subFill", "stitch", "stripe")) {
            all.put(colour, "#A1b2C3");
        }
        for (String flag : List.of("track", "moon", "seconds", "guards", "cyclops", "pushers", "integrated", "square",
                "digital", "screws", "claws", "crownLeft")) {
            all.put(flag, false);
        }
        all.put("links", 5);
        all.put("date", 12);
        all.put("width", 0.5);
        all.put("twoTone", 16777215);
        all.put("subdials", List.of(12, 6, 9));
        all.put("glb", "/models/royal-oak-2.glb");

        Map<String, Object> checked = DesignTraits.validate(all);

        assertThat(checked).isEqualTo(all);
        assertThat(checked.keySet()).containsExactlyElementsOf(all.keySet());
        assertThatThrownBy(() -> checked.put("moon", true)).isInstanceOf(UnsupportedOperationException.class);
        assertThat(DesignTraits.validate(Map.of())).isEmpty();
    }

    @Test
    void numbersMayArriveAsAnyWholeOrDecimalType() {
        Map<String, Object> checked = DesignTraits.validate(Map.of("width", 1, "date", 3L, "links", (short) 3, "twoTone", BigInteger.ZERO));
        assertThat(checked).containsEntry("width", 1).containsEntry("date", 3).containsEntry("links", 3).containsEntry("twoTone", 0);
    }

    @Test
    void rejectsUnknownKeysAndNulls() {
        rejected(one("sparkles", true), "sparkles");
        rejected(one("Bezel", "dive"), "Bezel");
        rejected(one("bezel", null), "bezel");
        rejected(one("diameter", 41), "diameter"); // comes from the catalogue, not from the design
        assertThatThrownBy(() -> DesignTraits.validate(one("x".repeat(500) + "<b>", 1)))
                .hasMessageNotContaining("<b>").hasMessageContaining("...");
        assertThatThrownBy(() -> DesignTraits.validate(null)).hasMessage("Traits are required");
    }

    @Test
    void rejectsValuesOfTheWrongKind() {
        rejected(one("bezel", "diamond"), "bezel");
        rejected(one("markers", 3), "markers");
        rejected(one("strap", "Leather"), "strap");
        for (Object colour : List.of("red", "#fff", "#12345g", "#1234567", " #123456", 0xFF0000)) {
            rejected(one("accent", colour), "accent");
        }
        for (Object flag : List.of("true", 1, "yes")) {
            rejected(one("guards", flag), "guards");
        }
        for (Object links : List.of(4, 3.0, "3", 4294967299L)) { // the last one would be 3 if cut to an int
            rejected(one("links", links), "links");
        }
        for (Object date : List.of(0, 13, 3.5, "3", true)) {
            rejected(one("date", date), "date");
        }
        for (Object width : List.of(0.4, 1.3, "1", true, Double.NaN, Double.POSITIVE_INFINITY)) {
            rejected(one("width", width), "width");
        }
        for (Object twoTone : List.of(-1, 16777216, "#d8a648")) {
            rejected(one("twoTone", twoTone), "twoTone");
        }
        for (Object subdials : List.of(List.of(), List.of(3, 3), List.of(1), List.of(3, 6, 9, 12), "3", List.of("3"), 3)) {
            rejected(one("subdials", subdials), "subdials");
        }
        for (Object glb : List.of("/models/../secret.glb", "https://evil.example/x.glb", "/models/Royal.glb",
                "/models/x.glb?y=1", "/models/x.gltf", "models/x.glb", "/models/.glb")) {
            rejected(one("glb", glb), "glb");
        }
    }

    @Test
    void rejectsMoreThanFortyKeys() {
        Map<String, Object> many = new LinkedHashMap<>();
        for (int i = 0; i <= DesignTraits.MAX_KEYS; i++) {
            many.put("key" + i, i);
        }
        assertThatThrownBy(() -> DesignTraits.validate(many)).isInstanceOf(TryOnException.class)
                .hasMessage("A design has at most 40 traits");
    }

    /** The seed is generated from the storefront's data; every row must pass the same rules as an administrator's edit. */
    @Test
    void everySeededDesignFollowsTheRules() throws IOException {
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V2__seed_designs.sql"));
        Matcher row = Pattern.compile("\\('([0-9a-f-]{36})', '(\\{.*?})'\\)").matcher(sql);
        ObjectMapper json = new ObjectMapper();
        Map<String, Map<String, Object>> seeded = new LinkedHashMap<>();
        while (row.find()) {
            Map<String, Object> traits = json.readValue(row.group(2).replace("''", "'"), new TypeReference<>() {});
            seeded.put(row.group(1), DesignTraits.validate(traits));
        }
        long rows = sql.lines().filter(line -> line.startsWith("('")).count();
        assertThat(seeded).hasSize((int) rows).hasSizeGreaterThan(100);
        assertThat(seeded.get("a1b2c3d4-0001-4000-8000-000000000001")).containsEntry("glb", "/models/submariner.glb");
    }
}
