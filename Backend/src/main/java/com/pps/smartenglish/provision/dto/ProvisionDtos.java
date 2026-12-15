package com.pps.smartenglish.provision.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** FR-CLS-08, D-206: giáo vụ cấp tài khoản, cấp khóa và xếp lớp hàng loạt. */
public final class ProvisionDtos {

    private ProvisionDtos() {}

    public enum Delivery { INVITE, TEMP_PASSWORD }

    public enum Mode { ALL_OR_NOTHING, SKIP_INVALID }

    /** Một dòng như đọc từ file hoặc form; ngày sinh để dạng chữ để lỗi định dạng báo đúng dòng. */
    public record StudentRow(
            Integer row,
            @Size(max = 64, message = "Tên đăng nhập quá dài") String username,
            @Size(max = 320, message = "Email quá dài") String email,
            @Size(max = 200, message = "Họ và tên quá dài") String fullName,
            @Size(max = 40, message = "Ngày sinh không hợp lệ") String dateOfBirth) {}

    public record Batch(
            @NotNull(message = "Chọn khóa học") Long courseId,
            @NotNull(message = "Chọn hạn học") LocalDate accessUntil,
            Long classId,
            Delivery delivery,
            Mode mode,
            boolean reissuePending,
            @NotEmpty(message = "Danh sách học viên trống") @Size(max = 500, message = "Tối đa 500 học viên mỗi lần") List<@Valid StudentRow> rows) {

        public Delivery deliveryOrDefault() {
            return delivery == null ? Delivery.INVITE : delivery;
        }

        public Mode modeOrDefault() {
            return mode == null ? Mode.ALL_OR_NOTHING : mode;
        }
    }

    /** Kết quả đọc file: chưa kiểm theo lô. */
    public record Preview(List<StudentRow> rows, List<String> warnings) {}

    /**
     * status: NEW (tạo mới), EXISTING (dùng tài khoản có sẵn và có thay đổi), UNCHANGED, ERROR.
     * access: CREATED / EXTENDED / UNCHANGED; placement: PLACE / ALREADY / NONE;
     * credential: INVITE / TEMP_PASSWORD / NONE. tempPassword chỉ có trong kết quả ghi, đúng một lần.
     */
    public record RowResult(int row, String username, String email, String fullName, String status, String access, String placement,
                            String credential, String tempPassword, String error) {}

    public record Summary(int total, int created, int reused, int unchanged, int errors, int placed, int credentials) {}

    /** batchError: lỗi cả lô (lớp hết chỗ...), khi có thì không ghi gì. */
    public record CheckResult(Summary summary, List<RowResult> rows, String batchError, boolean written) {}

    /** D-208: giáo vụ cấp lại mật khẩu tạm cho học viên (thường là học viên không có email). */
    public record PasswordResetRequest(@Size(max = 64, message = "Tên đăng nhập quá dài") String username) {}

    /** tempPassword chỉ trả đúng một lần trong body này. */
    public record PasswordReset(String username, String displayName, String tempPassword, Instant expiresAt) {}

    public record CourseOption(Long id, String title, String deliveryMode) {}
}
