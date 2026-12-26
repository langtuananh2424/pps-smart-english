package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.repository.PlacementLinkRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Link làm bài phía người dùng: tra theo hash, kiểm còn dùng được, giữ một lượt. */
@Component
class PlacementLinkService {

    private final PlacementLinkRepository links;
    private final Clock clock;

    PlacementLinkService(PlacementLinkRepository links, Clock clock) {
        this.links = links;
        this.clock = clock;
    }

    /** Mọi trường hợp không dùng được trả cùng một lỗi. */
    PlacementLink find(String token) {
        return token == null || token.isBlank() ? raise() : links.findByTokenHash(PlacementTokens.hash(token)).orElseGet(this::raise);
    }

    PlacementLink requireUsable(PlacementLink link, long testId) {
        return link.getBankId() == testId && link.usable(Instant.now(clock)) ? link : raise();
    }

    /** Trong giao dịch tạo lượt: tạo lượt lỗi thì lượt dùng được hoàn. */
    void claim(PlacementLink link) {
        if (links.claimUse(link.getId(), Instant.now(clock)) == 0) {
            raise();
        }
    }

    static ApiException invalid() {
        return ApiException.of(HttpStatus.NOT_FOUND, "placement_link_invalid");
    }

    private <T> T raise() {
        throw invalid();
    }
}
