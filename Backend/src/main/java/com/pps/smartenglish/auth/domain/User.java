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
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "users")
@DynamicUpdate // chỉ ghi cột đã đổi, để đổi mật khẩu/sửa tài khoản không đè trạng thái khóa vừa được commit
public class User extends Auditable {

    public enum Status { ACTIVE, LOCKED, DELETED }

    /** Đuôi .invalid (RFC 2606) không bao giờ nhận thư: email giữ chỗ không gửi nhầm tới ai. */
    static final String DELETED_EMAIL_DOMAIN = "@deleted.invalid";
    /** Có '-' nên không trùng được tên người dùng chọn (Usernames). */
    static final String DELETED_USERNAME_PREFIX = "deleted-";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Tên đăng nhập (D-208), chữ thường, duy nhất. */
    @Column(nullable = false, length = 30)
    private String username;

    /** Không bắt buộc (D-208): học viên giáo vụ cấp hoặc tự đăng ký có thể chưa có email. */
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

    /** Tên đăng nhập gốc của tài khoản đã xóa; tên chính đã thành tên giữ chỗ. */
    @Column(name = "deleted_username", length = 30)
    private String deletedUsername;

    protected User() {}

    /** email null khi tài khoản không có email; verifiedAt chỉ có nghĩa khi có email. */
    public User(String username, String email, String passwordHash, Instant emailVerifiedAt) {
        this.username = username;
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
    public static User provisioned(String username, String email, LocalDate dateOfBirth) {
        User u = new User(username, email, null, null);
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

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public void rename(String username) {
        this.username = username;
    }

    /** Email mới (null = bỏ email) chưa được chủ hộp thư xác nhận nên phải xác thực lại. */
    public void changeEmail(String email) {
        this.email = email;
        this.emailVerifiedAt = null;
    }

    public boolean hasEmail() {
        return email != null;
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

    public String getDeletedUsername() {
        return deletedUsername;
    }

    /** Tài khoản không có email chỉ lấy lại mật khẩu qua nhân sự: cấp mật khẩu tạm, học viên thiết lập lại ở lần đăng nhập sau. */
    public void resetWithTempPassword(String passwordHash, Instant tempExpiresAt) {
        this.passwordHash = passwordHash;
        this.tempPasswordExpiresAt = tempExpiresAt;
        this.setupPending = true;
    }

    /**
     * Soft delete: giữ dòng và mọi dữ liệu học, chỉ đổi trạng thái và nhả email, tên đăng nhập gốc (đổi sang giá trị giữ chỗ
     * duy nhất theo id) để người đó đăng ký lại được bằng email, tên cũ như một tài khoản mới.
     */
    public void markDeleted(Instant at) {
        if (status == Status.DELETED) {
            throw new IllegalStateException("Account is deleted");
        }
        this.deletedEmail = email;
        this.email = email == null ? null : "deleted-" + id + DELETED_EMAIL_DOMAIN;
        this.deletedUsername = username;
        this.username = DELETED_USERNAME_PREFIX + id;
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
