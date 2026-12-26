package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.commerce.dto.ProductView;
import com.pps.smartenglish.commerce.repository.ProductRepository;
import com.pps.smartenglish.commerce.domain.Product;
import com.pps.smartenglish.commerce.dto.OrderView.CourseRef;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-COM-01: danh sách sản phẩm đang bán. */
@Service
public class ProductService {

    private final ProductRepository products;

    private final BonusSelection bonuses;

    ProductService(ProductRepository products, BonusSelection bonuses) {
        this.bonuses = bonuses;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<ProductView> listActive() {
        var active = products.findActive();
        var published = bonuses.published(active);
        return active.stream()
                .map(p -> {
                    var choices = refs(p.bonusCourseIds(Product.CHOICE), published);
                    return new ProductView(p.getId(), p.getType(), p.getName(), p.getPriceVnd(), p.getAccessDays(),
                            p.getAiQuota(), List.copyOf(p.getLevelIds()), refs(p.bonusCourseIds(Product.INCLUDED), published),
                            choices, Math.min(p.getBonusChoiceMax(), choices.size()));
                })
                .toList();
    }

    private static List<CourseRef> refs(List<Long> ids, Map<Long, CourseRef> published) {
        return ids.stream().map(published::get).filter(Objects::nonNull).toList();
    }
}
