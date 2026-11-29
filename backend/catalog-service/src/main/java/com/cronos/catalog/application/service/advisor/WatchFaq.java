package com.cronos.catalog.application.service.advisor;

import java.util.List;
import java.util.regex.Pattern;

/** General watch questions answered without AI. Input is lower case and without accents. */
final class WatchFaq {

    private record Entry(Pattern question, String es, String en) {}

    private static final String ASK = "(?=.*(que es|que son|que significa|que diferencia|diferencia|como funciona|para que sirve|explica|mejor|what is|what are|what does|difference|how does|explain|better|\\bor\\b|\\bo\\b))";

    private static final List<Entry> ENTRIES = List.of(
            entry("(?=.*(automatic))(?=.*(cuarzo|quartz)).*",
                    "Un automático se da cuerda con el movimiento de la muñeca y se valora por su mecánica. Uno de cuarzo usa pila, es más preciso y necesita menos cuidado.",
                    "An automatic is wound by the motion of your wrist and is valued for its mechanics. A quartz watch uses a battery, is more accurate and needs less care."),
            entry(ASK + ".*automatic.*",
                    "Un reloj automático es mecánico: un rotor le da cuerda con el movimiento de la muñeca. Si no lo usas, se detiene al agotarse la reserva de marcha.",
                    "An automatic watch is mechanical: a rotor winds it as your wrist moves. Left unworn, it stops when the power reserve runs out."),
            entry(ASK + ".*(cuarzo|quartz).*",
                    "Un reloj de cuarzo funciona con pila y un cristal de cuarzo que marca el ritmo. Es muy preciso y de poco mantenimiento.",
                    "A quartz watch runs on a battery, with a quartz crystal keeping time. It is very accurate and low maintenance."),
            entry(ASK + ".*(cuerda|manual).*",
                    "Un reloj de cuerda manual es mecánico y se carga girando la corona.",
                    "A manual watch is mechanical and is wound by turning the crown."),
            entry(ASK + ".*(cronografo|chronograph).*",
                    "Un cronógrafo es un reloj que además mide intervalos de tiempo, como un cronómetro, con pulsadores.",
                    "A chronograph also measures elapsed time, like a stopwatch, using pushers."),
            entry(ASK + ".*\\bgmt\\b.*",
                    "GMT indica que el reloj muestra una segunda zona horaria, útil para viajar.",
                    "GMT means the watch shows a second time zone, useful for travelling."),
            entry(ASK + ".*(bisel|bezel).*",
                    "El bisel es el anillo que rodea el cristal. En los relojes de buceo gira para medir el tiempo de inmersión.",
                    "The bezel is the ring around the crystal. On dive watches it rotates to time the dive."),
            entry(ASK + ".*(zafiro|sapphire).*",
                    "El cristal de zafiro es muy duro y resiste muy bien las rayaduras.",
                    "Sapphire crystal is very hard and resists scratches very well."),
            entry(ASK + ".*(reserva|power reserve).*",
                    "La reserva de marcha es el tiempo que un reloj mecánico funciona sin darle cuerda.",
                    "Power reserve is how long a mechanical watch runs without winding."),
            entry(ASK + ".*(resistencia al agua|water resistance|atm).*",
                    "La resistencia al agua es la presión soportada en pruebas, no una profundidad de uso libre: como guía, 50 m resiste salpicaduras, 100 m sirve para nadar y 200 m o más para deportes acuáticos.",
                    "Water resistance is tested pressure, not a depth to use freely: as a guide, 50 m handles splashes, 100 m suits swimming and 200 m or more suits water sports."),
            entry(".*(cuidar|cuidado|cuido|limpi|manten|revision|how (do i|to) (clean|care)|maintenance|service interval).*",
                    "Límpialo con un paño suave, evita golpes, imanes y químicos, y enjuágalo con agua dulce tras el mar si es resistente al agua. Los mecánicos conviene revisarlos periódicamente según indique el fabricante.",
                    "Clean it with a soft cloth, avoid knocks, magnets and chemicals, and rinse it in fresh water after the sea if it is water resistant. Mechanical watches need periodic service as the maker advises."),
            entry(".*(que tamano|que talla|muneca|what size|wrist).*(?<!mm)",
                    "Como guía, en muñecas pequeñas (menos de 16 cm) suelen quedar bien 36–39 mm; en medianas (16–18 cm), 39–42 mm; y en grandes, 42 mm o más.",
                    "As a guide, small wrists (under 16 cm) suit 36–39 mm, medium wrists (16–18 cm) 39–42 mm, and larger wrists 42 mm or more."),
            entry(".*(garantia|warranty|envio|entrega|delivery|shipping|descuento|discount|oferta|devoluc|return policy|refund).*",
                    "No tengo información sobre garantías, envíos, devoluciones ni descuentos, así que prefiero no inventarla.",
                    "I do not have information about warranties, delivery, returns or discounts, so I would rather not guess."),
            entry(".*(como compro|como comprar|como pago|como se paga|como puedo (comprar|pagar)|metodos? de pago|how (do|can) i (buy|pay|order)|payment method|checkout).*",
                    "Abre el reloj que te guste, agrégalo a la bolsa, inicia sesión y completa el pago en línea. Puedes seguir tu pedido en «Mis pedidos».",
                    "Open the watch you like, add it to the bag, sign in and complete the online payment. You can follow your order under “My orders”."));

    private WatchFaq() {}

    private static Entry entry(String regex, String es, String en) {
        return new Entry(Pattern.compile(regex, Pattern.DOTALL), es, en);
    }

    static String answer(String text, boolean spanish) {
        return ENTRIES.stream().filter(e -> e.question().matcher(text).matches()).findFirst()
                .map(e -> spanish ? e.es() : e.en()).orElse(null);
    }
}
