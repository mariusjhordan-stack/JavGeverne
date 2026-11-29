package com.cronos.web.view;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A JSON object as the templates read it. Spring's expression language refuses to read a key a map does not hold,
 * so a field a service leaves out ("story", "gallery") would break the page; here every key reads, absent ones as null.
 * Use {@link #has(Object)} when the difference matters.
 */
public final class Record extends LinkedHashMap<String, Object> {
    public Record() {
        super();
    }

    public Record(Map<String, ?> source) {
        super();
        source.forEach((k, v) -> put(k, wrap(v)));
    }

    @Override
    public boolean containsKey(Object key) {
        return true;
    }

    public boolean has(Object key) {
        return super.containsKey(key);
    }

    /** Turns every map inside a decoded JSON value into a Record. */
    @SuppressWarnings("unchecked")
    public static Object wrap(Object value) {
        if (value instanceof Record) return value;
        if (value instanceof Map<?, ?> map) return new Record((Map<String, ?>) map);
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object item : list) out.add(wrap(item));
            return out;
        }
        return value;
    }
}
