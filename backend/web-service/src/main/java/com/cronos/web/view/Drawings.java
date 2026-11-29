package com.cronos.web.view;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The house's drawn ornaments, written as SVG on the server so they are there before any script runs: the hero dial,
 * the small dials, the seal, the admin sub-dials and the case drawn to scale. The page's script then sets the hands
 * moving (elements marked data-hand="hour|minute|second").
 */
@Component("draw")
public class Drawings {
    public static final ZoneId GENEVA = ZoneId.of("Europe/Zurich");
    public static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};
    private static final double SYNODIC = 29.530588853;
    private static final long NEW_MOON = Instant.parse("2000-01-06T18:14:00Z").toEpochMilli();
    private static final AtomicLong IDS = new AtomicLong();

    /** A second photograph of the piece (a closer detail) shown on hover, or null. */
    public String secondImage(Object product) {
        if (!(product instanceof java.util.Map<?, ?> p) || p.get("imageUrl") == null) return null;
        Object main = p.get("imageUrl");
        if (p.get("gallery") instanceof java.util.List<?> gallery) {
            for (Object src : gallery) if (src != null && !String.valueOf(src).isBlank() && !src.equals(main)) return String.valueOf(src);
        }
        return null;
    }

    public String roman(int n) {
        return n >= 0 && n < ROMAN.length ? ROMAN[n] : String.valueOf(n);
    }

    public String pad(Object n) {
        return String.format("%02d", Integer.parseInt(String.valueOf(n)));
    }

    public String genevaClock(boolean seconds) {
        ZonedDateTime now = ZonedDateTime.now(GENEVA);
        return seconds ? String.format("%02d:%02d:%02d", now.getHour(), now.getMinute(), now.getSecond())
                : String.format("%02d:%02d", now.getHour(), now.getMinute());
    }

    /** A small watch face keeping Geneva time. Decorative. */
    public String miniDial(int size, boolean seconds, boolean light, String className) {
        ZonedDateTime now = ZonedDateTime.now(GENEVA);
        double minute = now.getMinute() * 6 + now.getSecond() * 0.1;
        double hour = (now.getHour() % 12) * 30 + now.getMinute() * 0.5;
        double second = now.getSecond() * 6;
        String face = light ? "#100e0b" : "#f7f3ec";
        String mark = light ? "#c3a067" : "#8a6a3b";
        StringBuilder s = new StringBuilder();
        s.append("<svg viewBox=\"-50 -50 100 100\" width=\"").append(size).append("\" height=\"").append(size)
                .append("\" class=\"").append(className == null ? "" : className).append("\" aria-hidden=\"true\" data-mini-dial")
                .append(seconds ? " data-seconds" : "").append(">");
        s.append("<circle r=\"48\" fill=\"").append(face).append("\" stroke=\"").append(mark).append("\" stroke-width=\"1.5\"/>");
        s.append("<circle r=\"43\" fill=\"none\" stroke=\"").append(mark).append("\" stroke-opacity=\"0.35\" stroke-width=\"0.6\"/>");
        for (int i = 0; i < 12; i++) {
            boolean major = i % 3 == 0;
            s.append("<line x1=\"0\" y1=\"").append(major ? -41 : -40).append("\" x2=\"0\" y2=\"").append(major ? -33 : -36)
                    .append("\" stroke=\"").append(mark).append("\" stroke-width=\"").append(major ? "2.2" : "1.1")
                    .append("\" transform=\"rotate(").append(i * 30).append(")\"/>");
        }
        s.append("<g stroke=\"").append(mark).append("\" stroke-linecap=\"round\">");
        s.append("<line x1=\"0\" y1=\"5\" x2=\"0\" y2=\"-22\" stroke-width=\"3.2\" data-hand=\"hour\" transform=\"rotate(").append(f(hour)).append(")\"/>");
        s.append("<line x1=\"0\" y1=\"6\" x2=\"0\" y2=\"-33\" stroke-width=\"2.2\" data-hand=\"minute\" transform=\"rotate(").append(f(minute)).append(")\"/>");
        if (seconds) {
            s.append("<line x1=\"0\" y1=\"9\" x2=\"0\" y2=\"-38\" stroke-width=\"0.8\" stroke=\"#dcc394\" data-hand=\"second\" transform=\"rotate(")
                    .append(f(second)).append(")\"/>");
        }
        s.append("</g><circle r=\"3\" fill=\"").append(mark).append("\"/></svg>");
        return s.toString();
    }

    /** The engraved ring of text around the CG monogram, stretched to the exact circumference in every language. */
    public String seal(String text, String className) {
        String id = "seal-" + IDS.incrementAndGet();
        int r = 46;
        return "<svg viewBox=\"0 0 120 120\" class=\"seal " + className + "\" aria-hidden=\"true\" focusable=\"false\">"
                + "<defs><path id=\"" + id + "\" d=\"M 60 " + (60 - r) + " a " + r + " " + r + " 0 1 1 0 " + (2 * r) + " a " + r + " " + r + " 0 1 1 0 " + (-2 * r) + "\"/></defs>"
                + "<circle cx=\"60\" cy=\"60\" r=\"57\" fill=\"none\" stroke=\"currentColor\" stroke-opacity=\"0.35\" stroke-width=\"0.5\"/>"
                + "<circle cx=\"60\" cy=\"60\" r=\"35\" fill=\"none\" stroke=\"currentColor\" stroke-opacity=\"0.35\" stroke-width=\"0.5\"/>"
                + "<g class=\"seal-ring\"><text font-size=\"7.2\" letter-spacing=\"2\" fill=\"currentColor\"><textPath href=\"#" + id + "\" textLength=\""
                + ((int) Math.floor(2 * Math.PI * r) - 4) + "\" lengthAdjust=\"spacing\">" + HtmlUtils.htmlEscape(text.toUpperCase(Locale.ROOT)) + "</textPath></text></g>"
                + "<text x=\"60\" y=\"67\" text-anchor=\"middle\" font-size=\"20\" font-style=\"italic\" font-weight=\"300\" fill=\"currentColor\" class=\"font-serif\">CG</text>"
                + "<rect x=\"57.6\" y=\"31.6\" width=\"4.8\" height=\"4.8\" fill=\"currentColor\" transform=\"rotate(45 60 34)\" opacity=\"0.7\"/></svg>";
    }

    /** A three-quarter arc filled to ratio (0 to 1), like a power-reserve indicator. */
    public String subDial(Object ratioValue, boolean dark) {
        double ratio = ratioValue instanceof Number n ? n.doubleValue() : 0;
        int r = 22;
        double length = Math.PI * 1.5 * r;
        double filled = Math.max(0, Math.min(1, ratio)) * length;
        StringBuilder s = new StringBuilder("<svg viewBox=\"-28 -28 56 56\" class=\"w-14 h-14 shrink-0\" aria-hidden=\"true\">");
        s.append("<circle r=\"").append(r).append("\" fill=\"none\" stroke=\"").append(dark ? "rgba(195,160,103,0.22)" : "rgba(43,38,32,0.12)")
                .append("\" stroke-width=\"3\" stroke-dasharray=\"").append(f(length)).append(" 999\" transform=\"rotate(135)\" stroke-linecap=\"round\"/>");
        s.append("<circle r=\"").append(r).append("\" fill=\"none\" stroke=\"").append(dark ? "#dcc394" : "#8a6a3b")
                .append("\" stroke-width=\"3\" stroke-dasharray=\"").append(f(filled)).append(" 999\" transform=\"rotate(135)\" stroke-linecap=\"round\"/>");
        for (int i = 0; i < 7; i++) {
            s.append("<line x1=\"0\" y1=\"").append(-r + 6).append("\" x2=\"0\" y2=\"").append(-r + 9).append("\" stroke=\"")
                    .append(dark ? "#c3a067" : "#8a6a3b").append("\" stroke-opacity=\"0.6\" stroke-width=\"0.8\" transform=\"rotate(")
                    .append(-135 + i * 45).append(")\"/>");
        }
        s.append("<circle r=\"2.2\" fill=\"").append(dark ? "#c3a067" : "#8a6a3b").append("\"/></svg>");
        return s.toString();
    }

    /** The case at its real size against a dashed 40 mm reference. Empty when the diameter is unknown. */
    public String caseSize(Object mm) {
        double d;
        try {
            d = Double.parseDouble(String.valueOf(mm).replaceAll("[^0-9.]", ""));
        } catch (NumberFormatException e) {
            return "";
        }
        if (d <= 0) return "";
        double scale = 1.25;
        double r = d / 2 * scale;
        double ref = 20 * scale;
        StringBuilder s = new StringBuilder("<svg viewBox=\"-36 -36 72 72\" class=\"w-24 h-24 shrink-0\" aria-hidden=\"true\">");
        s.append("<circle r=\"").append(f(ref)).append("\" fill=\"none\" stroke=\"currentColor\" stroke-opacity=\"0.25\" stroke-dasharray=\"1.5 2\"/>");
        s.append("<circle r=\"").append(f(r)).append("\" fill=\"rgba(195,160,103,0.10)\" stroke=\"#8a6a3b\" stroke-width=\"1\"/>");
        for (int i = 0; i < 12; i++) {
            s.append("<line x1=\"0\" y1=\"").append(f(-r + 1.2)).append("\" x2=\"0\" y2=\"").append(f(-r + (i % 3 != 0 ? 3 : 5)))
                    .append("\" stroke=\"#8a6a3b\" stroke-width=\"").append(i % 3 != 0 ? "0.5" : "0.9").append("\" transform=\"rotate(").append(i * 30).append(")\"/>");
        }
        s.append("<line x1=\"").append(f(-r)).append("\" y1=\"").append(f(r + 4)).append("\" x2=\"").append(f(r)).append("\" y2=\"").append(f(r + 4)).append("\" stroke=\"#8a6a3b\" stroke-width=\"0.6\"/>");
        s.append("<line x1=\"").append(f(-r)).append("\" y1=\"").append(f(r + 2)).append("\" x2=\"").append(f(-r)).append("\" y2=\"").append(f(r + 6)).append("\" stroke=\"#8a6a3b\" stroke-width=\"0.6\"/>");
        s.append("<line x1=\"").append(f(r)).append("\" y1=\"").append(f(r + 2)).append("\" x2=\"").append(f(r)).append("\" y2=\"").append(f(r + 6)).append("\" stroke=\"#8a6a3b\" stroke-width=\"0.6\"/>");
        return s.append("</svg>").toString();
    }

    /**
     * The working dial of the home page: Geneva time, a sweeping seconds hand, guilloché centre, Roman numerals,
     * a slowly turning engraved bezel, today's date and the moon's phase.
     */
    public String dialHero(String className) {
        final int R = 480;
        ZonedDateTime now = ZonedDateTime.now(GENEVA);
        int day = now.getDayOfMonth();
        double age = (((System.currentTimeMillis() - NEW_MOON) / 86400000.0) % SYNODIC + SYNODIC) % SYNODIC / SYNODIC;
        double moonTurn = (age - 0.5) * 180;
        double second = now.getSecond() / 60.0;
        double minute = (now.getMinute() + now.getSecond() / 60.0) / 60;
        double hour = ((now.getHour() % 12) + now.getMinute() / 60.0) / 12;

        StringBuilder s = new StringBuilder();
        s.append("<svg viewBox=\"").append(-R - 20).append(' ').append(-R - 20).append(' ').append((R + 20) * 2).append(' ').append((R + 20) * 2)
                .append("\" class=\"").append(className).append("\" aria-hidden=\"true\" focusable=\"false\" data-dial-hero>");
        s.append("<defs>")
                .append("<radialGradient id=\"dial-face\" cx=\"50%\" cy=\"42%\" r=\"60%\"><stop offset=\"0%\" stop-color=\"#2a241c\"/><stop offset=\"70%\" stop-color=\"#15120e\"/><stop offset=\"100%\" stop-color=\"#0b0907\"/></radialGradient>")
                .append("<linearGradient id=\"dial-gold\" x1=\"0\" y1=\"0\" x2=\"1\" y2=\"1\"><stop offset=\"0%\" stop-color=\"#ecd7ac\"/><stop offset=\"50%\" stop-color=\"#c3a067\"/><stop offset=\"100%\" stop-color=\"#8a6a3b\"/></linearGradient>")
                .append("<linearGradient id=\"dial-hand\" x1=\"0\" y1=\"0\" x2=\"1\" y2=\"0\"><stop offset=\"0%\" stop-color=\"#a8854c\"/><stop offset=\"50%\" stop-color=\"#f2e2bd\"/><stop offset=\"100%\" stop-color=\"#9b7a44\"/></linearGradient>")
                .append("<filter id=\"dial-shadow\" x=\"-20%\" y=\"-20%\" width=\"140%\" height=\"140%\"><feDropShadow dx=\"6\" dy=\"10\" stdDeviation=\"6\" flood-color=\"#000\" flood-opacity=\"0.55\"/></filter>")
                .append("<radialGradient id=\"dial-sheen\" data-sheen gradientUnits=\"userSpaceOnUse\" cx=\"").append(f(-R * 0.3)).append("\" cy=\"").append(f(-R * 0.35)).append("\" r=\"").append(f(R * 0.85))
                .append("\"><stop offset=\"0%\" stop-color=\"#fff6e2\" stop-opacity=\"0.13\"/><stop offset=\"45%\" stop-color=\"#fff6e2\" stop-opacity=\"0.035\"/><stop offset=\"100%\" stop-color=\"#fff6e2\" stop-opacity=\"0\"/></radialGradient>")
                .append("<radialGradient id=\"dial-night\" cx=\"50%\" cy=\"50%\" r=\"50%\"><stop offset=\"0%\" stop-color=\"#1f2a3d\"/><stop offset=\"100%\" stop-color=\"#0d1320\"/></radialGradient>")
                .append("<radialGradient id=\"dial-moon\" cx=\"40%\" cy=\"35%\" r=\"70%\"><stop offset=\"0%\" stop-color=\"#f7e7c2\"/><stop offset=\"100%\" stop-color=\"#b8945c\"/></radialGradient>")
                .append("<clipPath id=\"dial-moon-window\"><path d=\"M -66 212 A 66 66 0 0 1 66 212 A 22 22 0 0 0 22 212 A 22 22 0 0 0 -22 212 A 22 22 0 0 0 -66 212 Z\"/></clipPath>")
                .append("<path id=\"dial-bezel-text\" d=\"M 0 ").append(-R + 22).append(" a ").append(R - 22).append(' ').append(R - 22).append(" 0 1 1 0 ").append((R - 22) * 2)
                .append(" a ").append(R - 22).append(' ').append(R - 22).append(" 0 1 1 0 ").append(-(R - 22) * 2).append("\"/>")
                .append("</defs>");

        s.append("<circle r=\"").append(R + 14).append("\" fill=\"none\" stroke=\"url(#dial-gold)\" stroke-width=\"1.2\" opacity=\"0.55\"/>");
        s.append("<circle r=\"").append(R).append("\" fill=\"url(#dial-face)\"/>");
        s.append("<g class=\"dial-bezel\"><text fill=\"#c3a067\" opacity=\"0.55\" font-family=\"Jost, sans-serif\" font-size=\"15\" letter-spacing=\"9.5\">")
                .append("<textPath href=\"#dial-bezel-text\">CRONOS · GENÈVE · HAUTE HORLOGERIE · MCMLXXXVII · FAIT À LA MAIN · CRONOS · GENÈVE · HAUTE HORLOGERIE · MCMLXXXVII ·</textPath></text></g>");
        s.append("<circle r=\"").append(R - 46).append("\" fill=\"none\" stroke=\"#c3a067\" stroke-width=\"0.8\" opacity=\"0.35\"/>");

        s.append("<g opacity=\"0.9\">");
        for (int i = 0; i < 144; i++) {
            double[] a = polar(40, i / 144.0);
            double[] b = polar(300, i / 144.0);
            s.append("<line x1=\"").append(f(a[0])).append("\" y1=\"").append(f(a[1])).append("\" x2=\"").append(f(b[0])).append("\" y2=\"").append(f(b[1]))
                    .append("\" stroke=\"#f3e6c8\" stroke-width=\"0.6\" opacity=\"").append(i % 2 == 1 ? "0.035" : "0.06").append("\"/>");
        }
        for (int i = 0; i < 26; i++) {
            s.append("<circle r=\"").append(70 + i * 9).append("\" fill=\"none\" stroke=\"#c3a067\" stroke-width=\"0.5\" opacity=\"0.07\"/>");
        }
        s.append("</g><circle r=\"300\" fill=\"none\" stroke=\"#c3a067\" stroke-width=\"0.8\" opacity=\"0.3\"/>");

        for (int i = 0; i < 60; i++) {
            boolean five = i % 5 == 0;
            double[] a = polar(R - 58, i / 60.0);
            double[] b = polar(R - (five ? 82 : 68), i / 60.0);
            s.append("<line x1=\"").append(f(a[0])).append("\" y1=\"").append(f(a[1])).append("\" x2=\"").append(f(b[0])).append("\" y2=\"").append(f(b[1]))
                    .append("\" stroke=\"url(#dial-gold)\" stroke-width=\"").append(five ? "2.4" : "1").append("\" opacity=\"").append(five ? "0.95" : "0.55").append("\"/>");
        }
        for (int i = 1; i <= 12; i++) {
            double[] p = polar(R - 132, i / 12.0);
            boolean major = i % 3 == 0;
            s.append("<text x=\"").append(f(p[0])).append("\" y=\"").append(f(p[1])).append("\" text-anchor=\"middle\" dominant-baseline=\"central\" fill=\"url(#dial-gold)\"")
                    .append(" font-family=\"'Cormorant Garamond', serif\" font-size=\"").append(major ? 50 : 34).append("\" font-weight=\"400\" opacity=\"")
                    .append(major ? "1" : "0.8").append("\">").append(ROMAN[i]).append("</text>");
        }
        s.append("<text y=\"-150\" text-anchor=\"middle\" fill=\"#ecd7ac\" font-family=\"'Cormorant Garamond', serif\" font-size=\"34\" letter-spacing=\"9\">CRONOS</text>");
        s.append("<text y=\"-118\" text-anchor=\"middle\" fill=\"#c3a067\" font-family=\"'Cormorant Garamond', serif\" font-style=\"italic\" font-size=\"22\" letter-spacing=\"4\">Genève</text>");
        s.append("<text y=\"262\" text-anchor=\"middle\" fill=\"#c3a067\" opacity=\"0.6\" font-family=\"Jost, sans-serif\" font-size=\"12\" letter-spacing=\"5\">SWISS MADE</text>");

        s.append("<g clip-path=\"url(#dial-moon-window)\"><g transform=\"translate(0 212) rotate(").append(f(moonTurn)).append(")\"><circle r=\"66\" fill=\"url(#dial-night)\"/>");
        int[][] stars = {{-30, -44}, {24, -52}, {-8, -30}, {40, -24}, {-46, -18}, {30, 44}, {-24, 52}, {8, 30}, {-40, 24}, {46, 18}};
        for (int[] star : stars) s.append("<circle cx=\"").append(star[0]).append("\" cy=\"").append(star[1]).append("\" r=\"1.3\" fill=\"#ecd7ac\" opacity=\"0.8\"/>");
        s.append("<circle cy=\"-40\" r=\"19\" fill=\"url(#dial-moon)\"/><circle cy=\"40\" r=\"19\" fill=\"url(#dial-moon)\"/></g></g>");
        s.append("<path d=\"M -66 212 A 66 66 0 0 1 66 212\" fill=\"none\" stroke=\"url(#dial-gold)\" stroke-width=\"1.4\" opacity=\"0.8\"/>");
        s.append("<line x1=\"-74\" y1=\"212\" x2=\"74\" y2=\"212\" stroke=\"url(#dial-gold)\" stroke-width=\"1\" opacity=\"0.55\"/>");

        s.append("<rect x=\"196\" y=\"-21\" width=\"58\" height=\"42\" fill=\"#efe8db\" stroke=\"url(#dial-gold)\" stroke-width=\"2.5\"/>");
        s.append("<rect x=\"196\" y=\"-21\" width=\"58\" height=\"10\" fill=\"#000\" opacity=\"0.08\"/>");
        s.append("<text x=\"225\" y=\"2\" text-anchor=\"middle\" dominant-baseline=\"central\" fill=\"#100e0b\" font-family=\"'Cormorant Garamond', serif\" font-size=\"32\" font-weight=\"500\">")
                .append(day).append("</text>");

        s.append("<g filter=\"url(#dial-shadow)\">");
        s.append("<g data-hand=\"hour\" data-turn transform=\"rotate(").append(f(hour * 360)).append(")\"><path d=\"M 0 -215 L 13 -40 L 0 22 L -13 -40 Z\" fill=\"url(#dial-hand)\"/><path d=\"M 0 -215 L 0 22\" stroke=\"#7d6036\" stroke-width=\"1\" opacity=\"0.6\"/></g>");
        s.append("<g data-hand=\"minute\" data-turn transform=\"rotate(").append(f(minute * 360)).append(")\"><path d=\"M 0 -330 L 10 -50 L 0 26 L -10 -50 Z\" fill=\"url(#dial-hand)\"/><path d=\"M 0 -330 L 0 26\" stroke=\"#7d6036\" stroke-width=\"1\" opacity=\"0.6\"/></g>");
        s.append("<g data-hand=\"second\" data-turn transform=\"rotate(").append(f(second * 360)).append(")\"><line y1=\"70\" y2=\"-360\" stroke=\"#c9a46a\" stroke-width=\"2.2\" stroke-linecap=\"round\"/><circle cy=\"58\" r=\"11\" fill=\"#c9a46a\"/></g>");
        s.append("</g><circle r=\"14\" fill=\"url(#dial-gold)\"/><circle r=\"4\" fill=\"#3a2f22\"/>");
        s.append("<circle r=\"").append(R).append("\" fill=\"url(#dial-sheen)\" pointer-events=\"none\"/></svg>");
        return s.toString();
    }

    private static double[] polar(double r, double turn) {
        return new double[] {Math.sin(turn * Math.PI * 2) * r, -Math.cos(turn * Math.PI * 2) * r};
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
