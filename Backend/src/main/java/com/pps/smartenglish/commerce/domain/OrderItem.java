package com.pps.smartenglish.commerce.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.JoinColumn;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    /** Giá lúc mua: đổi giá sản phẩm sau đó không ảnh hưởng đơn cũ. */
    @Column(name = "price_vnd", nullable = false)
    private long priceVnd;

    /** FR-COM-08: khóa mở kèm chốt lúc mua. */
    @ElementCollection
    @CollectionTable(name = "order_item_bonus_courses", joinColumns = @JoinColumn(name = "order_item_id"))
    @Column(name = "course_id")
    private Set<Long> bonusCourseIds = new TreeSet<>();

    protected OrderItem() {}

    public OrderItem(Long orderId, Long productId, long priceVnd, Collection<Long> bonusCourseIds) {
        this.bonusCourseIds.addAll(bonusCourseIds);
        this.orderId = orderId;
        this.productId = productId;
        this.priceVnd = priceVnd;
    }

    public Set<Long> getBonusCourseIds() { return bonusCourseIds; }
    public Long getProductId() { return productId; }
    public long getPriceVnd() { return priceVnd; }
}
