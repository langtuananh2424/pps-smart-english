package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.dto.ConsentInput;
import com.pps.smartenglish.auth.domain.UserIdentity;
import com.pps.smartenglish.auth.repository.UserIdentityRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.auth.service.IdentityTokenVerifier.ExternalIdentity;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Đăng nhập bằng nhà cung cấp ngoài (hiện có Google; FR-AUTH-01). */
@Service
public class OAuthService {

    private final List<IdentityTokenVerifier> verifiers;
    private final UserRepository users;
    private final UserIdentityRepository identities;
    private final AccountFactory accounts;
    private final ConsentPolicy consents;
    private final SessionService sessions;
    private final TransactionTemplate tx;
    private final Clock clock;

    OAuthService(List<IdentityTokenVerifier> verifiers, UserRepository users, UserIdentityRepository identities,
                 AccountFactory accounts, ConsentPolicy consents, SessionService sessions, TransactionTemplate tx, Clock clock) {
        this.verifiers = verifiers;
        this.users = users;
        this.identities = identities;
        this.accounts = accounts;
        this.consents = consents;
        this.sessions = sessions;
        this.tx = tx;
        this.clock = clock;
    }

    public LoginResult login(String provider, String idToken, ConsentInput consent, String deviceLabel) {
        IdentityTokenVerifier verifier = verifiers.stream().filter(v -> provider.equals(v.provider())).findFirst()
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "oauth_provider_not_supported"));
        ExternalIdentity g = verifier.verify(idToken);
        User user = resolveOrRetry(provider, g, consent);
        if (user.isDeleted()) { // phòng hờ: liên kết của tài khoản đã xóa đã được gỡ khi xóa
            throw ApiException.unauthenticated();
        }
        if (user.getStatus() == User.Status.LOCKED) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "account_locked");
        }
        return sessions.open(user, deviceLabel);
    }

    /** Bấm hai lần lúc chưa có tài khoản: lần trước vừa tạo xong thì chạy lại một lần để vào đúng tài khoản đó. */
    private User resolveOrRetry(String provider, ExternalIdentity g, ConsentInput consent) {
        try {
            return tx.execute(status -> resolveUser(provider, g, consent));
        } catch (DataIntegrityViolationException e) {
            return tx.execute(status -> resolveUser(provider, g, consent));
        }
    }

    private User resolveUser(String provider, ExternalIdentity g, ConsentInput consent) {
        var existing = linkedUser(provider, g);
        if (existing.isPresent()) {
            return existing.get();
        }
        String email = g.email().trim().toLowerCase(Locale.ROOT);
        Instant now = clock.instant();
        var owner = users.idByEmail(email);
        if (owner.isPresent()) {
            users.lockRow(owner.get()); // khóa trước khi nạp: có thể sẽ ghi mật khẩu, xác thực email
            var linked = linkedUser(provider, g); // bấm hai lần: lần trước vừa nối xong trong lúc chờ khóa
            if (linked.isPresent()) {
                return linked.get();
            }
        }
        User user = users.findByEmail(email).orElse(null);
        if (user == null) {
            // Tên đăng nhập tự sinh từ email Google; học viên vẫn đăng nhập Google hoặc bằng email như trước (D-208).
            user = accounts.createStudent(accounts.generateUsername(email), email, null, now, displayName(g, email),
                    consents.require(consent));
        } else if (user.getEmailVerifiedAt() == null) {
            // Chặn kẻ đăng ký trước bằng email của người khác: bỏ mật khẩu và mọi phiên cũ trước khi nối.
            user.setPasswordHash(null);
            user.setEmailVerifiedAt(now);
            sessions.revokeAll(user.getId()); // flush hai thay đổi trên trước khi UPDATE
        }
        identities.save(new UserIdentity(user.getId(), provider, g.subject()));
        return user;
    }

    private Optional<User> linkedUser(String provider, ExternalIdentity g) {
        return identities.findByProviderAndProviderSubject(provider, g.subject()).map(i -> users.findById(i.getUserId()).orElseThrow());
    }

    private static String displayName(ExternalIdentity g, String email) {
        String name = g.name() == null || g.name().isBlank() ? email.substring(0, email.indexOf('@')) : g.name().trim();
        return name.length() > 100 ? name.substring(0, 100) : name;
    }
}
