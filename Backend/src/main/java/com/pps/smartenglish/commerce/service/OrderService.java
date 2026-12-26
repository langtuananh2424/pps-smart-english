package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.commerce.domain.OrderItem;
import com.pps.smartenglish.commerce.domain.Product;
import com.pps.smartenglish.commerce.domain.ShopOrder;
import com.pps.smartenglish.commerce.dto.CreateOrderRequest;
import com.pps.smartenglish.commerce.dto.OrderCreated;
import com.pps.smartenglish.commerce.dto.OrderCreated.PaymentInfo;
import com.pps.smartenglish.commerce.dto.OrderView;
import com.pps.smartenglish.commerce.payment.PaymentGateway;
import com.pps.smartenglish.commerce.payment.FakePaymentGateway;
import com.pps.smartenglish.commerce.payment.PaymentGateway.Link;
import com.pps.smartenglish.commerce.payment.PaymentGateway.LinkRequest;
import com.pps.smartenglish.commerce.payment.PaymentGateway.LinkReservation;
import com.pps.smartenglish.commerce.payment.PaymentGatewayRegistry;
import com.pps.smartenglish.commerce.dto.OrderView.CourseRef;
import com.pps.smartenglish.commerce.dto.OrderView.ItemView;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import com.pps.smartenglish.commerce.repository.OrderItemRepository;
import com.pps.smartenglish.commerce.repository.OrderRepository;
import com.pps.smartenglish.commerce.repository.ProductRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.idempotency.IdempotencyService;
import com.pps.smartenglish.shared.idempotency.IdempotencyService.Outcome;
import com.pps.smartenglish.shared.idempotency.IdempotencyService.Preparation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.TreeMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-COM-01 (tạo đơn, chốt giá), FR-COM-02 (xem đơn), FR-COM-06 (chặn gia hạn khóa vô thời hạn). */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private static final Duration LINK_COMMIT_GRACE = Duration.ofSeconds(5);

    private final ProductRepository products;
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final PaymentGatewayRegistry gateways;
    private final IdempotencyService idempotency;
    private final OrderCodeGenerator codes;
    private final EnrollmentRepository enrollments;
    private final BonusSelection bonuses;
    private final Clock clock;
    private final Duration ttl;

    OrderService(ProductRepository products, OrderRepository orders, OrderItemRepository items,
                 PaymentGatewayRegistry gateways, IdempotencyService idempotency, OrderCodeGenerator codes,
                 EnrollmentRepository enrollments, BonusSelection bonuses, Clock clock,
                 @Value("${app.commerce.order-ttl-minutes:30}") long ttlMinutes) {
        this.products = products;
        this.orders = orders;
        this.items = items;
        this.gateways = gateways;
        this.idempotency = idempotency;
        this.codes = codes;
        this.enrollments = enrollments;
        this.bonuses = bonuses;
        this.clock = clock;
        this.ttl = Duration.ofMinutes(ttlMinutes);
    }

    // Cố ý không @Transactional (kể cả NOT_SUPPORTED): persistence context dùng chung sẽ đọc lại đơn cũ.
    public Outcome<OrderCreated> create(long userId, String idempotencyKey, CreateOrderRequest req) {
        var gateway = gateways.active()
                .orElseThrow(() -> ApiException.of(HttpStatus.SERVICE_UNAVAILABLE, "payment_unavailable"));
        List<Long> ids = req.productIds().stream().sorted().toList();
        if (new HashSet<>(ids).size() != ids.size()) {
            throw ApiException.invalid("productIds", "product_duplicated_in_order");
        }
        // Băm theo tập sản phẩm đã sắp xếp: [1,2] và [2,1] là cùng một yêu cầu
        // Lựa chọn khóa tặng nằm trong yêu cầu; không chọn thì băm như cũ
        Map<Long, List<Long>> choices = new TreeMap<>();
        if (req.bonusChoices() != null) {
            req.bonusChoices().forEach((product, courses) -> {
                if (!courses.isEmpty()) {
                    choices.put(product, courses.stream().sorted().toList());
                }
            });
        }
        String hash = IdempotencyService.sha256(ids.stream().map(String::valueOf).collect(Collectors.joining(","))
                + (choices.isEmpty() ? "" : ";" + choices));
        var outcome = idempotency.executeDeferred(userId, idempotencyKey, hash, HttpStatus.CREATED.value(), OrderCreated.class,
                () -> place(userId, ids, choices, gateway), prepared -> finish(prepared, gateway));
        if (outcome == null) {
            throw paymentUnavailable();
        }
        var created = outcome.body();
        if (created.payment().simulatable() && !gateways.simulatable(FakePaymentGateway.PROVIDER)) {
            var payment = new PaymentInfo(created.payment().qrContent(), created.payment().expiresAt(), false);
            return new Outcome<>(outcome.status(), new OrderCreated(created.code(), created.status(), created.totalVnd(), payment));
        }
        return outcome;
    }

    @Transactional(readOnly = true)
    public OrderView get(long userId, String code) {
        var order = orders.findByCodeAndUserId(code, userId)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "order_not_found"));
        return view(order);
    }

    // Khóa dòng user để các key khác nhau vẫn dùng chung một đơn chờ (D-77).
    private Preparation place(long userId, List<Long> ids, Map<Long, List<Long>> choices, PaymentGateway gateway) {
        enrollments.lockUser(userId);
        List<Product> chosen = products.findWithLevels(ids);
        if (chosen.size() != ids.size() || chosen.stream().anyMatch(p -> !p.isActive())) {
            throw ApiException.invalid("productIds", "product_unavailable");
        }
        var levelIds = chosen.stream().filter(p -> !"AI_ADDON".equals(p.getType()))
                .flatMap(p -> p.getLevelIds().stream()).toList();
        if (!levelIds.isEmpty() && enrollments.existsUnlimited(userId, levelIds)) {
            throw ApiException.of(HttpStatus.CONFLICT, "course_unlimited");
        }
        var bonus = bonuses.resolve(userId, chosen, choices, Instant.now(clock));
        // Dùng lại đơn chờ sau khi kiểm: đơn tạo trước khi có quyền vô thời hạn không được trả lại
        var reusable = findReusable(userId, bonus);
        if (reusable != null) {
            return new Preparation(reusable.getCode(), false);
        }
        long total = chosen.stream().mapToLong(Product::getPriceVnd).sum();
        // cắt về micro giây như cột DB để lần mở lại đơn trả đúng giá trị cũ
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(ttl).truncatedTo(ChronoUnit.MICROS);
        var order = new ShopOrder(userId, uniqueCode(), total, expiresAt);
        LinkReservation reservation = gateway.reserveLink().orElse(null);
        if (reservation != null) {
            order.reservePayment(gateway.providerCode(), reservation.providerOrderCode(),
                    now.plus(reservation.timeout()).plus(LINK_COMMIT_GRACE));
        } else {
            var link = gateway.createPaymentLink(linkRequest(order));
            order.attachPayment(gateway.providerCode(), link.qrContent(), link.paymentLinkId(), link.transferContent());
        }
        orders.save(order);
        items.saveAll(chosen.stream().map(p -> new OrderItem(order.getId(), p.getId(), p.getPriceVnd(), bonus.get(p.getId()))).toList());
        return new Preparation(order.getCode(), reservation != null);
    }

    private OrderCreated finish(Preparation prepared, PaymentGateway gateway) {
        var order = orders.findByCode(prepared.resourceCode()).orElseThrow();
        if (prepared.owner() && ShopOrder.PENDING.equals(order.effectiveStatus(Instant.now(clock)))) {
            createReservedLink(order, gateway);
            order = orders.findByCode(prepared.resourceCode()).orElseThrow();
        }
        long delayMillis = 100;
        while (order.getQrContent() == null && ShopOrder.PENDING.equals(order.effectiveStatus(Instant.now(clock)))) {
            try {
                Thread.sleep(delayMillis);
                delayMillis = Math.min(delayMillis * 2, 800);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw paymentUnavailable();
            }
            order = orders.findByCode(prepared.resourceCode()).orElseThrow();
        }
        if (order.getQrContent() == null && !ShopOrder.PAID.equals(order.getStatus())) {
            orders.expireUnlinked(order.getId(), Instant.now(clock));
            return null;
        }
        return new OrderCreated(order.getCode(), order.effectiveStatus(Instant.now(clock)), order.getTotalVnd(), paymentInfo(order));
    }

    private void createReservedLink(ShopOrder order, PaymentGateway gateway) {
        Link link;
        try {
            link = gateway.createPaymentLink(linkRequest(order));
        } catch (ApiException e) {
            log.warn("Payment link for order {} failed ({})", order.getCode(), gateway.providerCode());
            orders.expireUnlinked(order.getId(), Instant.now(clock));
            return;
        }
        orders.completePaymentLink(order.getId(), link.qrContent(), link.paymentLinkId(), link.transferContent(), Instant.now(clock));
    }

    private static LinkRequest linkRequest(ShopOrder order) {
        return new LinkRequest(order.getCode(), order.getTotalVnd(), fakeTransferContent(order.getCode()),
                order.getExpiresAt(), order.getProviderOrderCode());
    }

    private static ApiException paymentUnavailable() {
        return ApiException.of(HttpStatus.SERVICE_UNAVAILABLE, "payment_unavailable");
    }

    private PaymentInfo paymentInfo(ShopOrder order) {
        return new PaymentInfo(order.getQrContent(), order.getExpiresAt(), gateways.simulatable(order.getProvider()));
    }

    /** Cùng gói và cùng bản chụp khóa mở kèm mới là cùng một đơn (D-77, FR-COM-08). */
    private ShopOrder findReusable(long userId, Map<Long, Set<Long>> wanted) {
        for (var o : orders.findLivePending(userId, Instant.now(clock))) {
            if (items.findByOrderId(o.getId()).stream()
                    .collect(Collectors.toMap(OrderItem::getProductId, i -> Set.copyOf(i.getBonusCourseIds()))).equals(wanted)) {
                return o;
            }
        }
        return null;
    }

    private static String fakeTransferContent(String code) {
        return "Thanh toan " + code;
    }

    /** Nhờ unique(orders.code) làm lưới an toàn cuối; vòng lặp này chỉ để khỏi vấp va chạm hiếm. */
    private String uniqueCode() {
        String code;
        do {
            code = codes.next();
        } while (orders.existsByCode(code));
        return code;
    }

    /** Dùng chung cho GET /orders/{code} và endpoint giả lập thanh toán. */
    @Transactional(readOnly = true)
    public OrderView view(ShopOrder order) {
        String status = order.effectiveStatus(Instant.now(clock));
        boolean pending = ShopOrder.PENDING.equals(status);
        return new OrderView(order.getCode(), status, order.getTotalVnd(), order.getPaidAt(), order.getExpiresAt(),
                withBonus(order.getId(), withCourses(items.findViews(order.getId()))),
                pending && order.getQrContent() != null ? paymentInfo(order) : null,
                pending ? transferContent(order) : null);
    }

    private static String transferContent(ShopOrder order) {
        if (order.getTransferContent() == null && FakePaymentGateway.PROVIDER.equals(order.getProvider())) {
            return fakeTransferContent(order.getCode());
        }
        return order.getTransferContent();
    }

    private List<ItemView> withBonus(long orderId, List<ItemView> views) {
        Map<Long, List<CourseRef>> byProduct = new HashMap<>();
        for (Object[] r : items.findBonusCourses(orderId)) {
            byProduct.computeIfAbsent((Long) r[0], k -> new ArrayList<>()).add(new CourseRef((Long) r[1], (String) r[2], (String) r[3]));
        }
        return views.stream().map(v -> v.withBonus(byProduct.getOrDefault(v.productId(), List.of()))).toList();
    }

    /** Gắn khóa học của từng gói (product, level, course); gói lượt AI không có khóa. */
    private List<ItemView> withCourses(List<ItemView> views) {
        Map<Long, CourseRef> byProduct = new HashMap<>();
        for (Object[] r : items.findCourses(views.stream().map(ItemView::productId).toList())) {
            byProduct.putIfAbsent((Long) r[0], new CourseRef((Long) r[1], (String) r[2], (String) r[3]));
        }
        return views.stream().map(v -> v.withCourse(byProduct.get(v.productId()))).toList();
    }
}
