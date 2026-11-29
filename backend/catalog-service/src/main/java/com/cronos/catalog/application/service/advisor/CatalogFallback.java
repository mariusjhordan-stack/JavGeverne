package com.cronos.catalog.application.service.advisor;

import com.cronos.catalog.application.dto.ProductView;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Answers from catalogue data alone, without any AI, when no model is available. Every figure is a stored value. */
final class CatalogFallback {

    record Answer(String text, List<ProductView> products) {}

    /** The customer's limit: in US dollars to compare with prices, and as they said it to repeat it back. */
    private record Budget(BigDecimal usd, String label) {}

    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\w.,])(\\d{1,3}(?:[.,]\\d{3})+|\\d{1,7})(?:[.,]\\d{1,2})?\\s*(k\\b|mil\\b|thousand\\b)?(?!\\s*(?:mm|m|metros?|meters?|atm|bar|horas?|hours?)\\b)(?![\\w])");
    private static final Pattern SOLES = Pattern.compile("\\b(soles?|pen)\\b|s/");
    private static final Pattern EUROS = Pattern.compile("\\b(euros?|eur)\\b|€");
    private static final Pattern DOLLARS = Pattern.compile("\\$|\\busd\\b|dolar|dollar");
    /** Currencies the shop does not show prices in. */
    private static final Pattern OTHER_CURRENCY = Pattern.compile("\\b(pesos?|francos?|francs?|libras?|pounds?|yen(es)?|reales?|chf|gbp|mxn)\\b|£|¥");
    private static final Pattern DETAILS = Pattern.compile(
            "\\bmm\\b|milimetro|tamano|diametro|\\bsize|diameter|movimiento|movement|automatic|cuarzo|quartz|agua|water|material|correa|strap|precio|price|cuesta|cost|stock|disponib|availab|reserva|compar|caracter|brazalete|bracelet|pulsera|cristal|crystal|vidrio|color|autonomia|cuanto dura|referencia|reference|quedan|unidades|pila|bateria|battery|sumerg|mojar|nadar|swim|muneca|wrist|\\beste\\b|\\bese\\b|detail|detalle|esfera|dial");
    /** Words that narrow a question to some specifications (kept in step with describe). */
    private static final Pattern SPECIFIC = Pattern.compile(
            "precio|price|cuesta|cost|vale|\\bmm\\b|milimetro|tamano|diametro|size|diameter|grande|muneca|wrist|movimiento|movement"
            + "|automatic|cuarzo|quartz|cuerda|pila|bateria|battery|material|acero|steel|\\boro\\b|gold|agua|water|sumerg|mojar|nadar|swim|buce"
            + "|correa|strap|brazalete|bracelet|pulsera|cristal|crystal|vidrio|zafiro|sapphire|esfera|dial|color|reserva|reserve"
            + "|autonomia|cuanto dura|referencia|reference|stock|disponib|availab|quedan|unidades|\\bhay\\b");
    private static final Pattern WATCHES = Pattern.compile(
            "reloj|watch|rolex|omega|tag heuer|presupuesto|budget|dolar|dollar|usd|\\$|soles?\\b|euros?\\b|€|s/|regalo|gift|compr|buy|recom|barat|cheap|caro|expensive|coleccion|collection|marca|brand|movimiento|movement|automatic|modelo|\\bmodels?\\b|^(hola|hi|hello|buenas)\\b");
    /** Style keyword → fragment of the category slug. */
    private static final Map<Pattern, String> STYLES = Map.of(
            Pattern.compile("buce|buzo|\\bdiv(e|ing)|mar\\b|nadar|swim"), "div",
            Pattern.compile("deport|sport"), "sport",
            Pattern.compile("formal|vestir|elegant|dress|boda|wedding"), "dress",
            Pattern.compile("cronog|chrono"), "chrono",
            Pattern.compile("pilot|aviador|campo\\b|field|explorad"), "field",
            Pattern.compile("minimal|sencill|simple"), "minimal",
            Pattern.compile("digital"), "digital");

    private CatalogFallback() {}

    /**
     * @param shown the currency the customer reads prices in; a budget given without a currency is taken to be in it.
     */
    static Answer answer(List<String> userTexts, List<String> allTexts, List<ProductView> available, boolean es, DisplayCurrency shown) {
        List<String> newestFirst = userTexts.stream().map(CatalogFallback::normalize).toList().reversed();
        String last = newestFirst.getFirst();
        Budget budget = newestFirst.stream().filter(t -> named(t, available).isEmpty() || stated(t) != null)
                .map(t -> amount(t, shown)).filter(b -> b != null).findFirst().orElse(null);
        List<ProductView> named = named(last, available);
        String style = style(last);

        String general = WatchFaq.answer(last, es);
        if (general != null && named.isEmpty()) {
            return new Answer(general, List.of());
        }
        if (OTHER_CURRENCY.matcher(last).find() && named.isEmpty()) {
            return new Answer(es ? "¿Cuánto sería en " + shown.name(true) + "? Te muestro los precios en soles, dólares o euros."
                                 : "How much is that in " + shown.name(false) + "? I can show prices in soles, US dollars or euros.", List.of());
        }
        boolean plural = last.matches(".*(relojes|watches|modelos|models|cuales|todos|mas barat|mas car|cheapest|most expensive).*");
        if (DETAILS.matcher(last).find() && !(plural && named.isEmpty())) {
            List<ProductView> about = named;
            for (String earlier : allTexts.reversed()) {
                if (!about.isEmpty()) {
                    break;
                }
                about = named(normalize(earlier), available); // "how many mm is it?" refers to the last watch mentioned
            }
            if (!about.isEmpty()) {
                List<ProductView> picked = about.stream().limit(3).toList();
                return new Answer(picked.stream().map(p -> describe(p, last, es, shown)).collect(Collectors.joining("\n")), picked);
            }
        } else if (!named.isEmpty()) {
            List<ProductView> picked = named.stream().limit(3).toList();
            return new Answer(picked.stream().map(p -> describe(p, last, es, shown)).collect(Collectors.joining("\n")), picked);
        }
        Answer listing = listing(last, budget, style, available, es, shown);
        if (listing != null) {
            return listing;
        }
        boolean inScope = amount(last, shown) != null || style != null || DETAILS.matcher(last).find() || WATCHES.matcher(last).find();
        if (!inScope) {
            return new Answer(AdvisorService.refusal(es, shown), List.of());
        }
        if (budget == null) {
            return new Answer(es ? "¿Qué presupuesto aproximado tienes, en " + shown.name(true) + "?"
                                 : "What is your approximate budget, in " + shown.name(false) + "?", List.of());
        }
        String wanted = style;
        for (int i = 1; wanted == null && i < newestFirst.size(); i++) {
            wanted = style(newestFirst.get(i));
        }
        final String category = wanted;
        List<ProductView> fits = available.stream().filter(p -> p.price().compareTo(budget.usd()) <= 0)
                .sorted(Comparator.comparing(ProductView::price).reversed()).toList();
        if (fits.isEmpty()) {
            String lowest = available.stream().min(Comparator.comparing(ProductView::price))
                    .map(p -> p.name() + " (" + price(p, shown) + ")").orElse("-");
            return new Answer((es ? "No tenemos relojes por " + budget.label() + " o menos. El más accesible es: "
                                  : "We have no watches at " + budget.label() + " or less. The most affordable is: ") + lowest + ".", List.of());
        }
        List<ProductView> styled = category == null ? fits : fits.stream()
                .filter(p -> p.categorySlug() != null && p.categorySlug().contains(category)).toList();
        boolean noStyle = styled.isEmpty();
        String intro = noStyle
                ? (es ? "No tenemos ese estilo dentro de " : "We do not have that style within ")
                    + budget.label() + (es ? ", pero sí estas opciones:" : ", but these are available:")
                : (es ? "Estas opciones entran en tu presupuesto de " : "These options are within your budget of ") + budget.label() + ":";
        List<ProductView> picked = (noStyle ? fits : styled).stream().limit(3).toList();
        return new Answer(intro + picked.stream().map(p -> "\n• " + p.name() + " (" + price(p, shown) + ")").collect(Collectors.joining()), picked);
    }

    private static List<ProductView> named(String text, List<ProductView> available) {
        return available.stream().filter(p -> {
            String brand = normalize(p.brandName());
            for (String word : normalize(p.name()).split("[^a-z0-9]+")) {
                if (word.length() >= 5 && !brand.contains(word) && !word.equals("chronograph") && !word.equals("professional")
                        && text.contains(word)) {
                    return true;
                }
            }
            return false;
        }).toList();
    }

    private static String style(String text) {
        return STYLES.entrySet().stream().filter(e -> e.getKey().matcher(text).find()).map(Map.Entry::getValue).findFirst().orElse(null);
    }

    /** The currency a message names, or null when it names none of the three the shop shows. */
    private static DisplayCurrency stated(String text) {
        return SOLES.matcher(text).find() ? DisplayCurrency.PEN
                : EUROS.matcher(text).find() ? DisplayCurrency.EUR
                : DOLLARS.matcher(text).find() ? DisplayCurrency.USD : null;
    }

    /** A budget in the message, in the currency it names or else in the one the customer reads prices in. */
    private static Budget amount(String text, DisplayCurrency shown) {
        if (OTHER_CURRENCY.matcher(text).find()) {
            return null;
        }
        Matcher m = AMOUNT.matcher(text);
        BigDecimal found = null;
        while (m.find()) {
            BigDecimal value = new BigDecimal(m.group(1).replaceAll("[.,]", ""));
            if (m.group(2) != null) {
                value = value.multiply(BigDecimal.valueOf(1000));
            }
            if (value.compareTo(BigDecimal.valueOf(50)) >= 0) {
                found = value;
            }
        }
        if (found == null) {
            return null;
        }
        DisplayCurrency in = stated(text) == null ? shown : stated(text);
        return new Budget(in.toUsd(found), in.amount(found));
    }

    /** Cheapest / most expensive / by brand / by movement / everything, within the budget when there is one. */
    private static Answer listing(String text, Budget budget, String style, List<ProductView> available, boolean es, DisplayCurrency shown) {
        boolean cheap = text.matches(".*(barat|economic|accesible|cheap|affordable|lowest).*");
        boolean expensive = !cheap && text.matches(".*(mas caro|costos|expensive|highest).*");
        String brand = available.stream().map(ProductView::brandName).distinct()
                .filter(b -> text.matches(".*\\b" + Pattern.quote(normalize(b).split(" ")[0]) + "\\b.*")).findFirst().orElse(null);
        String movement = text.contains("automatic") ? "AUTOMATIC" : text.matches(".*(cuarzo|quartz).*") ? "QUARTZ"
                : text.matches(".*(cuerda|manual).*") ? "MANUAL" : null;
        boolean all = text.matches(".*(que relojes|cuales (hay|tienen|son)|todos|catalogo|modelos|which watches|what watches|models).*");
        if (!cheap && !expensive && brand == null && movement == null && !all) {
            return null;
        }
        Comparator<ProductView> byPrice = Comparator.comparing(ProductView::price);
        List<ProductView> found = available.stream()
                .filter(p -> brand == null || brand.equals(p.brandName()))
                .filter(p -> movement == null || movement.equals(p.movementType()))
                .filter(p -> style == null || (p.categorySlug() != null && p.categorySlug().contains(style)))
                .filter(p -> cheap || expensive || all || budget == null || p.price().compareTo(budget.usd()) <= 0)
                .sorted(expensive ? byPrice.reversed() : byPrice)
                .limit(cheap || expensive ? 3 : 12).toList();
        if (found.isEmpty() && budget != null && brand != null) {
            // The shop does carry the brand: say so with its prices, but recommend nothing over budget.
            List<ProductView> over = available.stream().filter(p -> brand.equals(p.brandName())).sorted(byPrice).limit(12).toList();
            return new Answer((es ? "Sí tenemos " + brand + ", aunque por encima de tu presupuesto de " + budget.label() + ":"
                                  : "We do carry " + brand + ", although above your budget of " + budget.label() + ":")
                    + over.stream().map(p -> "\n• " + p.name() + " (" + price(p, shown) + ")").collect(Collectors.joining()), List.of());
        }
        if (found.isEmpty()) {
            return new Answer(es ? "No tenemos un reloj así" + (budget == null ? "." : " dentro de tu presupuesto.")
                                 : "We have no watch like that" + (budget == null ? "." : " within your budget."), List.of());
        }
        String intro = cheap ? (es ? "De menor a mayor precio:" : "From the lowest price:")
                : expensive ? (es ? "De mayor a menor precio:" : "From the highest price:")
                : (es ? "Esto es lo que tenemos:" : "This is what we have:");
        return new Answer(intro + found.stream().map(p -> "\n• " + p.name() + " (" + price(p, shown) + ")").collect(Collectors.joining()),
                found.stream().limit(3).toList());
    }

    /** Only the specifications asked about, or the main ones when the question is open. */
    private static String describe(ProductView p, String question, boolean es, DisplayCurrency shown) {
        StringBuilder out = new StringBuilder(p.name()).append(": ");
        int start = out.length();
        boolean all = !SPECIFIC.matcher(question).find();
        if (all || question.matches(".*(precio|price|cuesta|cost|vale).*")) {
            detail(out, es ? "precio" : "price", price(p, shown));
        }
        if (all || question.matches(".*(\\bmm\\b|milimetro|tamano|diametro|size|diameter|grande|muneca|wrist).*")) {
            detail(out, es ? "diámetro" : "diameter", p.caseDiameter());
        }
        if (all || question.matches(".*(movimiento|movement|automatic|cuarzo|quartz|cuerda|pila|bateria|battery).*")) {
            detail(out, es ? "movimiento" : "movement", movement(p, es));
        }
        if (all || question.matches(".*(material|acero|steel|\\boro\\b|gold).*")) {
            detail(out, "material", value(p.caseMaterial(), es));
        }
        if (all || question.matches(".*(agua|water|sumerg|mojar|nadar|swim|buce).*")) {
            detail(out, es ? "resistencia al agua" : "water resistance", value(p.waterResistance(), es));
        }
        if (all || question.matches(".*(correa|strap|brazalete|bracelet|pulsera).*")) {
            detail(out, es ? "correa:" : "strap", value(p.strapMaterial(), es));
        }
        if (question.matches(".*(cristal|crystal|vidrio|zafiro|sapphire).*")) {
            detail(out, es ? "tipo:" : "crystal", value(p.crystalType(), es));
        }
        if (question.matches(".*(esfera|dial|color).*")) {
            detail(out, es ? "esfera" : "dial", value(p.dialColor(), es));
        }
        if (question.matches(".*(reserva|reserve|autonomia|cuanto dura).*")) {
            detail(out, es ? "reserva de marcha" : "power reserve", value(p.powerReserve(), es));
        }
        if (question.matches(".*(referencia|reference).*")) {
            detail(out, es ? "referencia" : "reference", p.referenceNumber());
        }
        if (question.matches(".*(stock|disponib|availab|quedan|unidades|\\bhay\\b).*")) {
            detail(out, es ? "unidades disponibles" : "units available", String.valueOf(p.stock()));
        }
        if (out.length() == start) {
            return p.name() + ": " + (es ? "no tengo ese dato." : "I do not have that information.");
        }
        return out.append(".").toString();
    }

    private static String movement(ProductView p, boolean es) {
        return switch (p.movementType() == null ? "" : p.movementType()) {
            case "AUTOMATIC" -> es ? "automático" : "automatic";
            case "MANUAL" -> es ? "cuerda manual" : "manual";
            case "QUARTZ" -> es ? "cuarzo" : "quartz";
            default -> null;
        };
    }

    /** The catalogue stores its values in English. */
    private static String value(String stored, boolean es) {
        if (stored == null || !es) {
            return stored;
        }
        return stored.replaceAll("^(Black|Brown|Tan|Blue|Green|Red|White|Orange|Grey|Sand|Navy) (Leather|Rubber|NATO) Strap$", "$2 ($1)")
                .replace("Leather", "cuero").replace("Rubber", "caucho").replace("NATO", "textil NATO")
                .replace("(Black)", "negro").replace("(Brown)", "marrón").replace("(Tan)", "tostado").replace("(Blue)", "azul").replace("(Green)", "verde")
                .replace("(Red)", "rojo").replace("(White)", "blanco").replace("(Orange)", "naranja").replace("(Grey)", "gris").replace("(Sand)", "arena").replace("(Navy)", "azul marino")
                .replace("Milanese Mesh Bracelet", "malla milanesa").replace("Five-link Steel Bracelet", "brazalete de acero de cinco eslabones").replace("Gold-tone Bracelet", "brazalete dorado")
                .replace("Titanium Bracelet", "brazalete de titanio").replace("Black Steel Bracelet", "brazalete de acero negro")
                .replace("Yellow Gold PVD Steel", "acero con PVD de oro amarillo").replace("Rose Gold PVD Steel", "acero con PVD de oro rosa").replace("Black PVD Steel", "acero con PVD negro")
                .replace("Titanium", "titanio").replace("Bronze", "bronce").replace("Mineral Crystal", "cristal mineral")
                .replaceAll("^Green$", "verde").replaceAll("^Grey$", "gris").replaceAll("^Silver$", "plateada").replaceAll("^Brown$", "marrón").replaceAll("^Cream$", "crema").replaceAll("^Red$", "roja")
                .replaceAll("^Orange$", "naranja").replaceAll("^Yellow$", "amarilla").replaceAll("^Pink$", "rosa").replaceAll("^Purple$", "violeta").replaceAll("^Turquoise$", "turquesa").replaceAll("^Salmon$", "salmón").replaceAll("^Champagne$", "champán")
                .replace("Oystersteel Bracelet", "brazalete de acero Oystersteel")
                .replace("Stainless Steel Bracelet", "brazalete de acero inoxidable")
                .replace("Jubilee Bracelet", "brazalete Jubilee")
                .replace("Oystersteel & White Gold", "acero Oystersteel y oro blanco")
                .replace("Oystersteel & Rose Gold", "acero Oystersteel y oro rosa").replace("White Gold Bracelet", "brazalete de oro blanco")
                .replace("Oyster Bracelet", "brazalete Oyster").replace("President Bracelet", "brazalete President")
                .replace("White Gold", "oro blanco").replace("Rose Gold", "oro rosa").replace("Yellow Gold", "oro amarillo")
                .replace("Stainless Steel", "acero inoxidable")
                .replace("Sapphire Crystal", "cristal de zafiro").replace("Hesalite Crystal", "cristal Hesalite")
                .replace("hours", "horas")
                .replaceAll("^Black$", "negra").replaceAll("^Blue$", "azul").replaceAll("^White$", "blanca");
    }

    private static void detail(StringBuilder out, String label, String value) {
        if (value != null && !value.isBlank()) {
            out.append(out.charAt(out.length() - 2) == ':' ? "" : ", ").append(label).append(" ").append(value);
        }
    }

    /** Catalogue prices are stored in US dollars; anything else is shown as stored. */
    private static String price(ProductView p, DisplayCurrency shown) {
        return "USD".equals(p.currency()) ? shown.price(p.price()) : plain(p.price()) + " " + p.currency();
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
