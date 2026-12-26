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
            @Size(max = 64, message = "{username_too_long}") String username,
            @Size(max = 320, message = "{email_input_too_long}") String email,
            @Size(max = 200, message = "{full_name_input_too_long}") String fullName,
            @Size(max = 40, message = "{date_of_birth_invalid}") String dateOfBirth) {}

    public record Batch(
            @NotNull(message = "{course_required}") Long courseId,
            @NotNull(message = "{access_until_required}") LocalDate accessUntil,
            Long classId,
            Delivery delivery,
            Mode mode,
            boolean reissuePending,
            @NotEmpty(message = "{student_list_empty}") @Size(max = 500, message = "{students_max}") List<@Valid StudentRow> rows) {

        public Delivery deliveryOrDefault() {
            return delivery == null ? Delivery.INVITE : delivery;
        }

        public Mode modeOrDefault() {
            return mode == null ? Mode.ALL_OR_NOTHING : mode;
        }
    }

    /** Kết quả đọc file: chưa kiểm theo lô. */
    public record Preview(List<StudentRow> rows, List<String> warnings, List<String> warningCodes) {}

    /**
     * status: NEW (tạo mới), EXISTING (dùng tài khoản có sẵn và có thay đổi), UNCHANGED, ERROR.
     * access: CREATED / EXTENDED / UNCHANGED; placement: PLACE / ALREADY / NONE;
     * credential: INVITE / TEMP_PASSWORD / NONE. tempPassword chỉ có trong kết quả ghi, đúng một lần.
     */
    public record RowResult(int row, String username, String email, String fullName, String status, String access, String placement,
                            String credential, String tempPassword, String error, String errorCode) {}

    public record Summary(int total, int created, int reused, int unchanged, int errors, int placed, int credentials) {}

    /** batchError: lỗi cả lô (lớp hết chỗ...), khi có thì không ghi gì. */
    public record CheckResult(Summary summary, List<RowResult> rows, String batchError, String batchErrorCode, boolean written) {}

    /** D-208: giáo vụ cấp lại mật khẩu tạm cho học viên (thường là học viên không có email). */
    public record PasswordResetRequest(@Size(max = 64, message = "{username_too_long}") String username) {}

    /** tempPassword chỉ trả đúng một lần trong body này. */
    public record PasswordReset(String username, String displayName, String tempPassword, Instant expiresAt) {}

    public record CourseOption(Long id, String title, String deliveryMode) {}
}
