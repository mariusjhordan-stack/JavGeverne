package com.cronos.tryon.domain.model;

import com.cronos.tryon.domain.exception.TryOnException;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a watch design may contain. Values arrive as parsed JSON (String, Boolean, Integer/Long, Double, List); only
 * known keys with values of the expected kind get through, so the browser's renderer never meets anything it does not
 * understand. Dial colour, diameter, metal and movement are not traits: they come from the catalogue.
 */
public final class DesignTraits {

    public static final int MAX_KEYS = 40;

    private static final Map<String, List<String>> CHOICES = Map.of(
            "markers", List.of("baton", "dots", "arabic", "roman", "thin", "gems", "none", "numerals"),
            "hands", List.of("baton", "thin", "arrow", "luminous", "skeleton"),
            "bezel", List.of("smooth", "dive", "gmt", "tachymeter", "fluted", "dodecagon", "octagon", "gems", "none", "roman"),
            "strap", List.of("leather", "rubber", "nato", "mesh"),
            "shape", List.of("cushion", "octagon", "rect", "tonneau"));
    private static final Set<String> COLOURS = Set.of("strapColor", "bezelColor", "bezelTop", "bezelBottom", "accent",
            "gmtHand", "lumeColor", "subRing", "subFill", "stitch", "stripe");
    private static final Set<String> FLAGS = Set.of("track", "moon", "seconds", "guards", "cyclops", "pushers",
            "integrated", "square", "digital", "screws", "claws", "crownLeft");
    private static final Set<String> OTHERS = Set.of("links", "date", "width", "twoTone", "subdials", "glb");
    private static final List<Integer> SUBDIAL_POSITIONS = List.of(3, 6, 9, 12);
    private static final Pattern COLOUR = Pattern.compile("#[0-9a-fA-F]{6}");
    // A model shipped with the storefront: no other host, no "..", no query string.
    private static final Pattern MODEL = Pattern.compile("/models/[a-z0-9-]+\\.glb");

    private DesignTraits() {}

    /** Returns a checked, read-only copy in the original key order, or throws INVALID_TRAITS naming the offending key. */
    public static Map<String, Object> validate(Map<String, ?> traits) {
        if (traits == null) {
            throw invalid("Traits are required");
        }
        if (traits.size() > MAX_KEYS) {
            throw invalid("A design has at most " + MAX_KEYS + " traits");
        }
        Map<String, Object> checked = new LinkedHashMap<>();
        traits.forEach((key, value) -> checked.put(key, check(key, value)));
        return Collections.unmodifiableMap(checked);
    }

    private static Object check(String key, Object value) {
        if (!isKnown(key)) {
            throw invalid("Unknown trait '" + printable(key) + "'");
        }
        if (value == null) {
            throw invalid("Trait '" + key + "' cannot be null");
        }
        List<String> choices = CHOICES.get(key);
        if (choices != null) {
            if (value instanceof String s && choices.contains(s)) return s;
            throw invalid("Trait '" + key + "' must be one of: " + String.join(", ", choices));
        }
        if (COLOURS.contains(key)) {
            if (value instanceof String s && COLOUR.matcher(s).matches()) return s;
            throw invalid("Trait '" + key + "' must be a colour written as #rrggbb");
        }
        if (FLAGS.contains(key)) {
            if (value instanceof Boolean b) return b;
            throw invalid("Trait '" + key + "' must be true or false");
        }
        return switch (key) {
            case "links" -> {
                Integer n = whole(value);
                if (n != null && (n == 3 || n == 5)) yield n;
                throw invalid("Trait 'links' must be 3 or 5");
            }
            case "date" -> between(key, value, 1, 12);
            case "twoTone" -> between(key, value, 0, 0xFFFFFF);
            case "width" -> {
                if (value instanceof Number n && n.doubleValue() >= 0.5 && n.doubleValue() <= 1.2) yield value;
                throw invalid("Trait 'width' must be a number from 0.5 to 1.2");
            }
            case "subdials" -> subdials(value);
            case "glb" -> {
                if (value instanceof String s && MODEL.matcher(s).matches()) yield s;
                throw invalid("Trait 'glb' must be a model path like /models/name.glb");
            }
            default -> throw new IllegalStateException("Unchecked trait " + key);
        };
    }

    private static boolean isKnown(String key) {
        return key != null && (CHOICES.containsKey(key) || COLOURS.contains(key) || FLAGS.contains(key) || OTHERS.contains(key));
    }

    private static Integer between(String key, Object value, int min, int max) {
        Integer n = whole(value);
        if (n != null && n >= min && n <= max) return n;
        throw invalid("Trait '" + key + "' must be a whole number from " + min + " to " + max);
    }

    /** Positions of the small dials, clockwise hours: one to three of 3, 6, 9 and 12, each at most once. */
    private static List<Integer> subdials(Object value) {
        if (value instanceof List<?> list && !list.isEmpty() && list.size() <= 3) {
            List<Integer> positions = new ArrayList<>();
            for (Object item : list) {
                Integer n = whole(item);
                if (n == null || !SUBDIAL_POSITIONS.contains(n) || positions.contains(n)) {
                    throw invalid("Trait 'subdials' must list one to three different positions among 3, 6, 9 and 12");
                }
                positions.add(n);
            }
            return List.copyOf(positions);
        }
        throw invalid("Trait 'subdials' must list one to three different positions among 3, 6, 9 and 12");
    }

    /** The value as an int when it is a JSON whole number that fits one; null for 1.5, "3", true, 2^40... */
    private static Integer whole(Object value) {
        long n;
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            n = ((Number) value).longValue();
        } else if (value instanceof BigInteger big && big.bitLength() < 32) {
            n = big.longValue();
        } else {
            return null;
        }
        return n >= Integer.MIN_VALUE && n <= Integer.MAX_VALUE ? (int) n : null;
    }

    // Unknown keys are echoed back in the error, so keep them short and plain.
    private static String printable(String key) {
        if (key == null) return "null";
        String plain = key.replaceAll("[^A-Za-z0-9_-]", "?");
        return plain.length() > 40 ? plain.substring(0, 40) + "..." : plain;
    }

    private static TryOnException invalid(String message) {
        return TryOnException.invalid(TryOnException.INVALID_TRAITS, message);
    }
}
