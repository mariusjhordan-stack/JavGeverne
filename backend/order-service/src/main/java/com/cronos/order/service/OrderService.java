package com.cronos.order.service;

import com.cronos.order.client.CatalogClient;
import com.cronos.order.client.NotificationClient;
import com.cronos.order.dto.CreateOrderRequest;
import com.cronos.order.dto.OrderResponse;
import com.cronos.order.entity.Order;
import com.cronos.order.entity.OrderItem;
import com.cronos.order.entity.OrderStatus;
import com.cronos.order.repository.OrderRepository;
import com.cronos.order.repository.OrderStatusHistoryRepository;
import com.cronos.order.security.ApiException;
import com.cronos.order.security.RequestUser;
import com.cronos.order.service.OrderStateService.Change;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final Set<OrderStatus> ADMIN_TARGETS =
            EnumSet.of(OrderStatus.PROCESSING, OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.CANCELLED);
    public static final Set<OrderStatus> PURCHASED = EnumSet.of(
            OrderStatus.PAID, OrderStatus.PROCESSING, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    public enum PaymentResult { APPROVED, REJECTED, PENDING, REFUNDED }

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final OrderStateService state;
    private final CatalogClient catalog;
    private final NotificationClient notifications;
    private final long reservationTtlMinutes;
    private final String frontendUrl;

    public OrderService(OrderRepository orderRepository, OrderStatusHistoryRepository historyRepository,
                        OrderStateService state, CatalogClient catalog, NotificationClient notifications,
                        @Value("${app.orders.reservation-ttl-minutes:60}") long reservationTtlMinutes,
                        @Value("${FRONTEND_URL:http://localhost:5173}") String frontendUrl) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.state = state;
        this.catalog = catalog;
        this.notifications = notifications;
        this.reservationTtlMinutes = reservationTtlMinutes;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    public OrderResponse create(RequestUser user, CreateOrderRequest request) {
        UUID orderId = UUID.randomUUID();
        CatalogClient.Reservation reservation = catalog.reserve(orderId,
                request.items().stream().map(i -> new CatalogClient.Item(i.productId(), i.quantity())).toList());
        try {
            Order order = new Order(orderId, user.id(), user.email());
            BigDecimal subtotal = BigDecimal.ZERO;
            for (CatalogClient.ReservedLine line : reservation.items()) {
                OrderItem item = new OrderItem();
                item.setProductId(line.productId());
                item.setProductName(line.brandName() == null || line.name().startsWith(line.brandName())
                        ? line.name() : line.brandName() + " " + line.name());
                item.setProductImage(line.imageUrl());
                item.setQuantity(line.quantity());
                item.setUnitPrice(line.unitPrice());
                item.setTotalPrice(line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())));
                order.addItem(item);
                subtotal = subtotal.add(item.getTotalPrice());
            }
            order.setSubtotal(subtotal);
            order.setTax(BigDecimal.ZERO);
            order.setTotal(subtotal);
            order.setCurrency(reservation.currency());
            order.setShippingAddress(request.shippingAddress().trim());
            order.setEmailLanguage(request.language() == null ? "en" : request.language());
            order.setExpiresAt(LocalDateTime.now().plusMinutes(reservationTtlMinutes));
            Order saved = state.create(order);
            log.info("Order created: id={}, userId={}, total={} {}", saved.getId(), user.id(), saved.getTotal(), saved.getCurrency());
            notifications.send("ORDER_CREATED", saved, orderCreatedSubject(saved), orderCreatedText(saved),
                    orderCreatedEmail(saved));
            return toResponse(saved);
        } catch (RuntimeException e) {
            releaseQuietly(orderId);
            throw e;
        }
    }

    public List<OrderResponse> listOwn(RequestUser user) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(user.id()).stream().map(this::toResponse).toList();
    }

    public OrderResponse getForUser(UUID orderId, RequestUser user) {
        Order order = orderRepository.findById(orderId)
                .filter(o -> user.isAdmin() || o.getUserId().equals(user.id()))
                .orElseThrow(() -> ApiException.notFound("Order"));
        return toResponse(order);
    }

    public OrderResponse getInternal(UUID orderId) {
        return toResponse(orderRepository.findById(orderId).orElseThrow(() -> ApiException.notFound("Order")));
    }

    public OrderResponse cancelOwn(UUID orderId, RequestUser user) {
        Order order = orderRepository.findById(orderId).filter(o -> o.getUserId().equals(user.id()))
                .orElseThrow(() -> ApiException.notFound("Order"));
        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.PAYMENT_FAILED) {
            throw ApiException.conflict("CANNOT_CANCEL", "This order can no longer be cancelled");
        }
        return toResponse(cancel(orderId, "customer", "CUSTOMER_REQUEST"));
    }

    public Page<OrderResponse> adminList(String status, UUID userId, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("createdAt").descending());
        Page<Order> orders;
        if (userId != null) {
            orders = orderRepository.findByUserId(userId, pageable);
        } else if (status != null && !status.isBlank()) {
            orders = orderRepository.findByStatus(parseStatus(status), pageable);
        } else {
            orders = orderRepository.findAll(pageable);
        }
        return orders.map(this::toResponse);
    }

    /** Fulfilment steps only. Payment states are never set by a person: they come from the payment service. */
    public OrderResponse adminTransition(UUID orderId, String target, RequestUser admin) {
        OrderStatus status = parseStatus(target);
        if (!ADMIN_TARGETS.contains(status)) {
            throw ApiException.conflict("STATUS_NOT_ASSIGNABLE", "Status " + status + " is set by the payment process, not manually");
        }
        if (status == OrderStatus.CANCELLED) {
            return toResponse(cancel(orderId, admin.email(), "CANCELLED_BY_STORE"));
        }
        Change change = withRetry(() -> state.transition(orderId, status, admin.email(), null, null));
        if (change.changed()) {
            String label = label(status, change.order());
            notifications.send("ORDER_" + status.name(), change.order(),
                    isSpanish(change.order()) ? "Pedido " + shortId(change.order()) + ": " + label
                            : "Your order " + shortId(change.order()) + " is " + label,
                    isSpanish(change.order()) ? "El estado de su pedido se actualizó a " + label + "."
                            : "Your order status changed to " + label + ".");
        }
        return toResponse(change.order());
    }

    public Map<String, Object> stats() {
        Map<String, Object> byStatus = new LinkedHashMap<>();
        long total = 0;
        for (OrderStatus s : OrderStatus.values()) {
            long count = orderRepository.countByStatus(s);
            byStatus.put(s.name(), count);
            total += count;
        }
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalOrders", total);
        stats.put("byStatus", byStatus);
        stats.put("revenue", orderRepository.sumTotalByStatusIn(PURCHASED));
        return stats;
    }

    public boolean hasPurchased(UUID userId, UUID productId) {
        return orderRepository.hasPurchased(userId, productId, PURCHASED);
    }

    /** Called by payment-service after it verified the payment with the provider. Idempotent. */
    public OrderResponse applyPaymentResult(UUID orderId, PaymentResult result, String paymentId) {
        Order order = orderRepository.findById(orderId).orElseThrow(() -> ApiException.notFound("Order"));
        Consumer<Order> paymentInfo = o -> {
            o.setPaymentId(paymentId);
            o.setPaymentStatus(result.name());
        };
        switch (result) {
            case APPROVED -> {
                if (order.getStatus() == OrderStatus.CANCELLED) {
                    log.error("Payment {} approved for cancelled order {}: manual refund required", paymentId, orderId);
                    state.annotate(orderId, "Payment " + paymentId + " was approved after cancellation: refund required");
                    return toResponse(orderRepository.findById(orderId).orElseThrow());
                }
                if (order.getStatus().awaitingPayment()) {
                    Change change = withRetry(() -> state.transition(orderId, OrderStatus.PAID, "payment-service",
                            "Payment " + paymentId + " approved", paymentInfo.andThen(o -> o.setPaidAt(LocalDateTime.now()))));
                    if (change.changed()) {
                        if (!catalog.confirm(orderId)) {
                            log.error("Order {} was paid but its stock reservation was already released", orderId);
                            state.annotate(orderId, "Paid after the stock reservation was released: verify availability");
                        }
                        notifications.send("PAYMENT_APPROVED", change.order(), paymentConfirmedSubject(change.order()),
                                paymentConfirmedText(change.order()),
                                paymentConfirmedEmail(change.order()));
                    }
                    return toResponse(change.order());
                }
            }
            case REJECTED -> {
                if (order.getStatus() == OrderStatus.PENDING || order.getStatus() == OrderStatus.PAYMENT_PENDING) {
                    Change change = withRetry(() -> state.transition(orderId, OrderStatus.PAYMENT_FAILED, "payment-service",
                            "Payment " + paymentId + " rejected", paymentInfo));
                    if (change.changed()) {
                        boolean spanish = isSpanish(change.order());
                        notifications.send("PAYMENT_REJECTED", change.order(),
                                spanish ? "Pago no completado para el pedido " + shortId(change.order())
                                        : "Payment not completed for order " + shortId(change.order()),
                                spanish
                                        ? "No se pudo aprobar su pago. Puede intentarlo de nuevo desde la página de su pedido mientras la reserva siga activa."
                                        : "Your payment was not approved. You can try again from your order page while the reservation is active.");
                    }
                    return toResponse(change.order());
                }
            }
            case PENDING -> {
                if (order.getStatus() == OrderStatus.PENDING || order.getStatus() == OrderStatus.PAYMENT_FAILED) {
                    return toResponse(withRetry(() -> state.transition(orderId, OrderStatus.PAYMENT_PENDING, "payment-service",
                            "Payment " + paymentId + " in process", paymentInfo)).order());
                }
            }
            case REFUNDED -> {
                if (order.getStatus().paidOrLater()) {
                    Change change = withRetry(() -> state.transition(orderId, OrderStatus.REFUNDED, "payment-service",
                            "Payment " + paymentId + " refunded", paymentInfo));
                    if (change.changed()) {
                        releaseStock(orderId);
                        boolean spanish = isSpanish(change.order());
                        notifications.send("ORDER_REFUNDED", change.order(),
                                spanish ? "Reembolso emitido para el pedido " + shortId(change.order())
                                        : "Refund issued for order " + shortId(change.order()),
                                spanish ? "El importe de su pago ha sido reembolsado." : "Your payment was refunded.");
                    }
                    return toResponse(change.order());
                }
            }
        }
        return toResponse(order);
    }

    public Order cancel(UUID orderId, String actor, String reason) {
        Change change = withRetry(() -> state.transition(orderId, OrderStatus.CANCELLED, actor, reason, o -> o.setCancelReason(reason)));
        if (change.changed()) {
            releaseStock(orderId);
            boolean spanish = isSpanish(change.order());
            notifications.send("ORDER_CANCELLED", change.order(),
                    spanish ? "Pedido " + shortId(change.order()) + " cancelado"
                            : "Order " + shortId(change.order()) + " cancelled",
                    "EXPIRED".equals(reason)
                            ? spanish
                                    ? "Su pedido fue cancelado porque el pago no se completó dentro del plazo. Los artículos reservados ya están disponibles nuevamente."
                                    : "Your order was cancelled because payment was not completed in time. The reserved items are available again."
                            : spanish ? "Su pedido fue cancelado." : "Your order was cancelled.");
        }
        return change.order();
    }

    public void releaseStock(UUID orderId) {
        try {
            catalog.release(orderId);
            state.markStockReleased(orderId);
        } catch (RuntimeException e) {
            log.warn("Stock release for order {} postponed: {}", orderId, e.getMessage());
        }
    }

    private void releaseQuietly(UUID orderId) {
        try {
            catalog.release(orderId);
        } catch (RuntimeException e) {
            log.error("Could not release stock for failed order {}: {}", orderId, e.getMessage());
        }
    }

    private static Change withRetry(java.util.function.Supplier<Change> action) {
        OptimisticLockingFailureException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return action.get();
            } catch (OptimisticLockingFailureException e) {
                last = e;
            }
        }
        throw last;
    }

    private static OrderStatus parseStatus(String value) {
        try {
            return OrderStatus.valueOf(value.trim().toUpperCase());
        } catch (RuntimeException e) {
            throw ApiException.badRequest("Unknown order status");
        }
    }

    private static String shortId(Order order) {
        return "#" + order.getId().toString().substring(0, 8).toUpperCase();
    }

    private static boolean isSpanish(Order order) {
        return "es".equals(order.getEmailLanguage());
    }

    private String orderCreatedSubject(Order order) {
        return isSpanish(order) ? "Pedido recibido " + shortId(order) : "We received your order " + shortId(order);
    }

    private String orderCreatedText(Order order) {
        if (isSpanish(order)) {
            return "Estimado cliente:\n\n"
                    + "Nos complace confirmar que recibimos su pedido " + shortId(order) + ". Importe total: "
                    + formatAmount(order, order.getTotal()) + ". Los artículos seleccionados están reservados hasta que complete el pago.\n\n"
                    + "Atentamente,\nAtención al Cliente de Cronos Genève";
        }
        return "Dear Customer,\n\n"
                + "We are pleased to confirm that we have received your order " + shortId(order) + ". Total: "
                + formatAmount(order, order.getTotal()) + ". Your timepieces are reserved until payment is completed.\n\n"
                + "Kind regards,\nCronos Genève Customer Care";
    }

    private String paymentConfirmedSubject(Order order) {
        return isSpanish(order)
                ? "Confirmación de pago | Pedido " + shortId(order) + " | Cronos Genève"
                : "Payment confirmation | Order " + shortId(order) + " | Cronos Genève";
    }

    private String paymentConfirmedText(Order order) {
        if (isSpanish(order)) {
            return "Estimado cliente:\n\n"
                    + "Nos complace confirmar que recibimos correctamente su pago de " + formatAmount(order, order.getTotal())
                    + " para el pedido " + shortId(order) + ".\n\n"
                    + "Nuestro equipo ya está preparando su pedido. Le avisaremos cuando cambie el estado. Puede consultar los detalles "
                    + "iniciando sesión en su cuenta.\n\n"
                    + "Gracias por elegir Cronos Genève.\n\n"
                    + "Atentamente,\nAtención al Cliente de Cronos Genève";
        }
        return "Dear Customer,\n\n"
                + "We are pleased to confirm that your payment of " + formatAmount(order, order.getTotal())
                + " for order " + shortId(order) + " has been received successfully.\n\n"
                + "Our team is now preparing your order. We will notify you as soon as its status changes. "
                + "You may review your order details at any time by signing in to your account.\n\n"
                + "Thank you for choosing Cronos Genève.\n\n"
                + "Kind regards,\nCronos Genève Customer Care";
    }

    private static String formatAmount(Order order, BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(isSpanish(order) ? Locale.forLanguageTag("es-ES") : Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount) + " " + order.getCurrency();
    }

    private String orderCreatedEmail(Order order) {
        boolean spanish = isSpanish(order);
        return orderEmail(order,
                spanish ? "Pedido recibido" : "Order received",
                spanish ? "Gracias por su pedido" : "Thank you for your order",
                spanish ? "Pendiente de pago" : "Awaiting payment",
                spanish
                        ? "Nos complace confirmar que recibimos su pedido. Hemos reservado los relojes seleccionados mientras completa el pago."
                        : "We are pleased to confirm that we have received your order. The selected timepieces have been reserved while you complete payment.",
                spanish
                        ? "Su reserva permanecerá activa hasta completar el pago. Una vez confirmado, comenzaremos a preparar su pedido y le mantendremos informado."
                        : "Your reservation remains active until payment is completed. Once payment is confirmed, we will begin preparing your order and keep you informed.",
                spanish
                        ? "Si necesita ayuda, responda a este correo. Gracias por elegir Cronos Genève."
                        : "Should you require assistance, please reply to this email. Thank you for choosing Cronos Genève.");
    }

    private String paymentConfirmedEmail(Order order) {
        boolean spanish = isSpanish(order);
        return orderEmail(order,
                spanish ? "Pago confirmado" : "Payment confirmed",
                spanish ? "Su pago ha sido confirmado" : "Your payment is confirmed",
                spanish ? "Pagado" : "Paid",
                spanish
                        ? "Nos complace confirmar que recibimos correctamente su pago de " + formatAmount(order, order.getTotal())
                                + " para el pedido " + shortId(order) + "."
                        : "We are pleased to confirm that your payment of " + formatAmount(order, order.getTotal())
                                + " for order " + shortId(order) + " has been received successfully.",
                spanish
                        ? "Nuestro equipo ya está preparando su pedido. Le avisaremos cuando cambie el estado."
                        : "Our team is now preparing your order. We will notify you as soon as its status changes.",
                spanish
                        ? "Puede consultar los detalles de su pedido iniciando sesión en su cuenta. Gracias por elegir Cronos Genève."
                        : "You may review your order details at any time by signing in to your account. Thank you for choosing Cronos Genève.");
    }

    private String orderEmail(Order order, String eyebrow, String heading, String status,
                              String introduction, String notice, String closing) {
        String reference = shortId(order);
        boolean spanish = isSpanish(order);
        StringBuilder html = new StringBuilder("""
                <!doctype html>
                <html><body style="margin:0;padding:32px 12px;background:#f4f1eb;color:#252525;font-family:Arial,Helvetica,sans-serif">
                <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="max-width:640px;margin:auto;background:#ffffff">
                  <tr><td style="padding:30px 36px;background:#18211f;color:#ffffff;text-align:center;border-bottom:4px solid #b89a5a">
                    <div style="font-family:Georgia,serif;font-size:25px;letter-spacing:4px">CRONOS GENÈVE</div>
                    <div style="margin-top:8px;color:#d7c69f;font-size:11px;letter-spacing:2px">""")
                .append(spanish ? "UNA SELECCIÓN DE RELOJES" : "A CURATED WATCH COLLECTION")
                .append("""
                  </td></tr>
                  <tr><td style="padding:36px">
                    <p style="margin:0 0 12px;color:#9a7a3c;font-size:11px;letter-spacing:2px;text-transform:uppercase">""")
                .append(htmlEscape(eyebrow))
                .append("""
                    </p>
                    <h1 style="margin:0 0 18px;font-family:Georgia,serif;font-size:28px;font-weight:normal">""")
                .append(htmlEscape(heading))
                .append("""
                    </h1>
                    <p style="margin:0 0 8px;line-height:1.7">""")
                .append(spanish ? "Estimado cliente:" : "Dear Customer,")
                .append("""
                    </p>
                    <p style="margin:0 0 24px;line-height:1.7;color:#555">""")
                .append(htmlEscape(introduction))
                .append("""
                    </p>
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="border-top:1px solid #e8e4dc;border-bottom:1px solid #e8e4dc">
                      <tr><td style="padding:14px 0;color:#777;font-size:13px">""")
                .append(spanish ? "Referencia del pedido" : "Order reference")
                .append("""
                      </td><td style="padding:14px 0;text-align:right;font-size:13px;font-weight:bold">""")
                .append(htmlEscape(reference))
                .append("""
                      </td></tr>
                      <tr><td style="padding:0 0 14px;color:#777;font-size:13px">""")
                .append(spanish ? "Estado" : "Status")
                .append("""
                      </td><td style="padding:0 0 14px;text-align:right;font-size:13px;font-weight:bold">""")
                .append(htmlEscape(status))
                .append("""
                      </td></tr>
                    </table>
                    <h2 style="margin:28px 0 12px;font-family:Georgia,serif;font-size:19px;font-weight:normal">""")
                .append(spanish ? "Su selección" : "Your selection")
                .append("""
                    </h2>
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0">
                """);
        for (OrderItem item : order.getItems()) {
            html.append("<tr><td style=\"padding:14px 10px 14px 0;border-top:1px solid #eee;vertical-align:middle;width:86px\">");
            String imageUrl = absoluteImageUrl(item.getProductImage());
            if (imageUrl != null) {
                html.append("<img src=\"").append(htmlEscape(imageUrl))
                        .append("\" width=\"72\" alt=\"").append(htmlEscape(item.getProductName()))
                        .append("\" style=\"display:block;width:72px;height:72px;object-fit:contain;background:#f7f6f3\">");
            }
            html.append("</td><td style=\"padding:14px 0;border-top:1px solid #eee;vertical-align:middle\">")
                    .append("<div style=\"font-size:14px;font-weight:bold\">").append(htmlEscape(item.getProductName())).append("</div>")
                    .append("<div style=\"margin-top:6px;color:#777;font-size:12px\">")
                    .append(spanish ? "Cantidad: " : "Quantity: ").append(item.getQuantity())
                    .append("</div></td><td style=\"padding:14px 0;border-top:1px solid #eee;text-align:right;white-space:nowrap;font-size:13px\">")
                    .append(htmlEscape(formatAmount(order, item.getTotalPrice()))).append("</td></tr>");
        }
        return html.append("""
                    </table>
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="margin-top:14px;border-top:1px solid #e8e4dc">
                      <tr><td style="padding:18px 0;font-size:14px;font-weight:bold">""")
                .append(spanish ? "Total" : "Total")
                .append("""
                      </td>
                          <td style="padding:18px 0;text-align:right;font-size:16px;font-weight:bold;color:#9a7a3c">
                """)
                .append(htmlEscape(formatAmount(order, order.getTotal()))).append("""
                          </td></tr>
                    </table>
                    <p style="margin:12px 0 0;padding:16px;background:#f7f6f3;color:#555;font-size:13px;line-height:1.7">
                """)
                .append(htmlEscape(notice))
                .append("""
                    </p>
                    <p style="margin:26px 0 0;line-height:1.7">""")
                .append(htmlEscape(closing))
                .append("""
                    </p>
                    <p style="margin:20px 0 0;color:#555;line-height:1.7">""")
                .append(spanish ? "Atentamente," : "Kind regards,")
                .append("""
                    <br><strong>""")
                .append(spanish ? "Atención al Cliente de Cronos Genève" : "Cronos Genève Customer Care")
                .append("""
                    </strong></p>
                  </td></tr>
                  <tr><td style="padding:18px 30px;background:#18211f;color:#c9c4b8;text-align:center;font-size:11px;line-height:1.6">
                    CRONOS GENÈVE · """)
                .append(spanish ? "RELOJES EXCEPCIONALES" : "EXCEPTIONAL TIMEPIECES")
                .append("""
                    <br>""")
                .append(htmlEscape(eyebrow))
                .append("""
                  </td></tr>
                </table>
                </body></html>
                """).toString();
    }

    private String absoluteImageUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(imageUrl.trim());
            if (!uri.isAbsolute() && imageUrl.startsWith("/")) {
                uri = URI.create(frontendUrl + imageUrl.trim());
            }
            String scheme = uri.getScheme();
            return uri.isAbsolute() && uri.getUserInfo() == null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    ? uri.toString() : null;
        } catch (IllegalArgumentException e) {
            log.warn("Skipping invalid product image URL in order email");
            return null;
        }
    }

    private static String htmlEscape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String label(OrderStatus status, Order order) {
        if (isSpanish(order)) {
            return switch (status) {
                case PROCESSING -> "en preparación";
                case SHIPPED -> "enviado";
                case DELIVERED -> "entregado";
                default -> status.name().toLowerCase().replace('_', ' ');
            };
        }
        return status.name().toLowerCase().replace('_', ' ');
    }

    private OrderResponse toResponse(Order order) {
        List<OrderResponse.Item> items = order.getItems().stream()
                .map(i -> new OrderResponse.Item(i.getId(), i.getProductId(), i.getProductName(), i.getProductImage(),
                        i.getQuantity(), i.getUnitPrice(), i.getTotalPrice()))
                .toList();
        List<OrderResponse.StatusChange> history = historyRepository.findByOrderIdOrderByCreatedAtAscIdAsc(order.getId()).stream()
                .map(h -> new OrderResponse.StatusChange(h.getFromStatus() == null ? null : h.getFromStatus().name(),
                        h.getToStatus().name(), h.getActor(), h.getNote(), h.getCreatedAt()))
                .toList();
        List<String> next = order.getStatus().allowedNext().stream().filter(ADMIN_TARGETS::contains).map(Enum::name).toList();
        return new OrderResponse(order.getId(), order.getUserId(), order.getUserEmail(), order.getStatus().name(),
                order.getSubtotal(), order.getTax(), order.getTotal(), order.getCurrency(), order.getShippingAddress(),
                order.getPaymentId(), order.getPaymentStatus(), order.getCancelReason(), items, history, next,
                order.getExpiresAt(), order.getPaidAt(), order.getCreatedAt(), order.getUpdatedAt());
    }
}
