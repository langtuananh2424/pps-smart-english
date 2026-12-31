package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken;
import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.repository.EmailTokenRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Token trong link email (xác thực / đặt lại mật khẩu): dùng một lần, có hạn. */
@Service
public class EmailTokenService {

    private final EmailTokenRepository repo;
    private final UserRepository users;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    EmailTokenService(EmailTokenRepository repo, UserRepository users, Clock clock, ApplicationEventPublisher events) {
        this.users = users;
        this.repo = repo;
        this.clock = clock;
        this.events = events;
    }

    /** Tạo token (DB chỉ giữ hash) rồi phát sự kiện để thư được gửi, sau commit nếu đang trong transaction. */
    public void issueAndSend(long userId, String email, Purpose purpose) {
        String raw = TokenUtil.newToken();
        repo.save(new EmailToken(userId, purpose, TokenUtil.hash(raw), clock.instant().plus(purpose.ttl())));
        events.publishEvent(new EmailTokenIssued(email, purpose, raw));
    }

    /** Kiểm trước khi làm việc tốn kém (BCrypt) mà chưa khóa gì; consume vẫn là chốt thật. */
    public void requireUsable(String raw, Purpose purpose) {
        if (repo.findByTokenHash(TokenUtil.hash(raw)).filter(t -> t.isUsable(purpose, clock.instant())).isEmpty()) {
            throw invalid();
        }
    }

    /** Đánh dấu đã dùng và trả userId; sai, hết hạn hoặc đã dùng thì 400 invalid_token. */
    public long consume(String raw, Purpose purpose) {
        String hash = TokenUtil.hash(raw);
        // Khóa user TRƯỚC khi đụng dòng token: cùng thứ tự user rồi token với sửa, xóa tài khoản, nên không deadlock.
        repo.findByTokenHash(hash).ifPresent(t -> users.lockRow(t.getUserId()));
        if (repo.consume(hash, purpose, clock.instant()) == 0) {
            throw invalid();
        }
        return repo.findByTokenHash(hash).orElseThrow().getUserId();
    }

    private static ApiException invalid() {
        return ApiException.of(HttpStatus.BAD_REQUEST, "invalid_token");
    }
}
