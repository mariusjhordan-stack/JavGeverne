package com.cronos.web.view;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Short notices shown in the corner after an action ("Profile updated"), carried across the redirect that follows a
 * form. The text is translated when the page is drawn; {@code detail} is appended as is (a product name, a count).
 */
public final class Toasts {
    public record Toast(String type, String text, String detail) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    public static final String KEY = "toasts";

    private Toasts() { }

    public static void success(RedirectAttributes flash, String text) { add(flash, "success", text, null); }
    public static void info(RedirectAttributes flash, String text) { add(flash, "info", text, null); }
    public static void error(RedirectAttributes flash, String text) { add(flash, "error", text, null); }

    @SuppressWarnings("unchecked")
    public static void add(RedirectAttributes flash, String type, String text, String detail) {
        List<Toast> list = (List<Toast>) flash.getFlashAttributes().get(KEY);
        if (list == null) {
            list = new ArrayList<>();
            flash.addFlashAttribute(KEY, list);
        }
        list.add(new Toast(type, text, detail));
    }
}
