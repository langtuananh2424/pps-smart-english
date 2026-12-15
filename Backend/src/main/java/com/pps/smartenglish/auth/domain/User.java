package com.pps.smartenglish.auth.domain;

import com.pps.smartenglish.shared.domain.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "users")
public class User extends Auditable {

    public enum Status { ACTIVE, LOCKED, DELETED }

    /** Đuôi .invalid (RFC 2606) không bao giờ nhận thư: email giữ chỗ không gửi nhầm tới ai. */
    static final String DELETED_EMAIL_DOMAIN = "@deleted.invalid";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    /** Null với tài khoản chỉ đăng nhập bằng Google. */
    @Column(name = "password_hash")
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "terms_version")
    private String termsVersion;

    @Column(name = "terms_accepted_at")
    private Instant termsAcceptedAt;

    /** Tài khoản do giáo vụ cấp, học viên chưa tự đặt mật khẩu và chấp thuận điều khoản (FR-AUTH-04, D-206). */
    @Column(name = "setup_pending", nullable = false)
    private boolean setupPending;

    /** Hạn mật khẩu tạm; null khi giao bằng email mời hoặc đã thiết lập. */
    @Column(name = "temp_password_expires_at")
    private Instant tempPasswordExpiresAt;

    /** Học viên tự xóa tài khoản (soft delete). */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Email gốc của tài khoản đã xóa, để nhân sự tra cứu; email chính đã thành địa chỉ giữ chỗ. */
    @Column(name = "deleted_email")
    private String deletedEmail;

    protected User() {}

    public User(String email, String passwordHash, Instant emailVerifiedAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.emailVerifiedAt = emailVerifiedAt;
    }

    public void recordConsent(LocalDate dateOfBirth, String termsVersion, Instant at) {
        this.dateOfBirth = dateOfBirth;
        this.termsVersion = termsVersion;
        this.termsAcceptedAt = at;
    }

    /** Tài khoản giáo vụ cấp: chưa có chấp thuận, chờ học viên thiết lập ở lần đầu (D-206). */
    public static User provisioned(String email, LocalDate dateOfBirth) {
        User u = new User(email, null, null);
        u.dateOfBirth = dateOfBirth;
        u.setupPending = true;
        return u;
    }

    /** passwordHash null khi giao bằng email mời. */
    public void issueCredential(String passwordHash, Instant tempExpiresAt) {
        this.passwordHash = passwordHash;
        this.tempPasswordExpiresAt = tempExpiresAt;
    }

    public void completeSetup(String passwordHash) {
        this.passwordHash = passwordHash;
        this.setupPending = false;
        this.tempPasswordExpiresAt = null;
    }

    public boolean isSetupPending() {
        return setupPending;
    }

    public Instant getTempPasswordExpiresAt() {
        return tempPasswordExpiresAt;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public void setEmailVerifiedAt(Instant emailVerifiedAt) {
        this.emailVerifiedAt = emailVerifiedAt;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    /** Mật khẩu do chính người dùng đặt (đặt lại qua email...) thì không còn là mật khẩu tạm. */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
        this.tempPasswordExpiresAt = null;
    }

    public Status getStatus() {
        return status;
    }

    public boolean isDeleted() {
        return status == Status.DELETED;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public String getDeletedEmail() {
        return deletedEmail;
    }

    /**
     * Soft delete: giữ dòng và mọi dữ liệu học, chỉ đổi trạng thái và nhả email gốc (đổi sang địa chỉ giữ chỗ duy nhất theo id)
     * để người đó đăng ký lại được bằng email cũ như một tài khoản mới.
     */
    public void markDeleted(Instant at) {
        if (status == Status.DELETED) {
            throw new IllegalStateException("Tài khoản đã xóa");
        }
        this.deletedEmail = email;
        this.email = "deleted-" + id + DELETED_EMAIL_DOMAIN;
        this.status = Status.DELETED;
        this.deletedAt = at;
    }

    /** Trả false nếu tài khoản đã bị khóa. Không gọi với tài khoản đã xóa (xem AccountAdminService). */
    public boolean lock() {
        if (status == Status.LOCKED) {
            return false;
        }
        status = Status.LOCKED;
        return true;
    }

    /** Trả false nếu tài khoản không bị khóa. */
    public boolean unlock() {
        if (status != Status.LOCKED) {
            return false;
        }
        status = Status.ACTIVE;
        return true;
    }
}
