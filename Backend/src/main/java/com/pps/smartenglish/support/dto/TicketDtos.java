package com.pps.smartenglish.support.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** FR-SUP-02: ticket và chat học viên với nhân viên. */
public final class TicketDtos {

    private TicketDtos() {}

    public record CreateTicket(
            @NotBlank(message = "{required}") @Size(max = 200, message = "{text_max}") String subject,
            @NotBlank(message = "{required}") @Size(max = 2000, message = "{text_max}") String message) {}

    public record SendMessage(@NotBlank(message = "{required}") @Size(max = 2000, message = "{text_max}") String body) {}

    public record MessageView(Long id, boolean fromStaff, String body, Instant createdAt) {}

    /** Phía học viên: chỉ biết đã có người nhận xử lý hay chưa, không lộ danh tính nhân viên. */
    public record TicketView(Long id, String subject, String status, boolean assigned, Instant lastMessageAt, Instant createdAt) {}

    public record TicketDetail(TicketView ticket, List<MessageView> messages) {}

    /** Hiện khi tạo ticket để giao diện báo ngoài giờ làm việc (FR-SUP-02). */
    public record Info(boolean inHours, String etaMessage, String zaloUrl, String hotline) {}

    public record CreatedTicket(TicketView ticket, Info info) {}

    /** Một nhân viên đã từng nhận ticket, để lọc hộp thư theo người nhận. */
    public record AssigneeOption(Long id, String name) {}

    /** assigneeName: tên hiển thị (hoặc email) của nhân viên đang nhận, null khi chưa ai nhận. */
    public record StaffTicketRow(Long id, String subject, String status, Long studentId, String studentEmail, String studentName,
                                 Long assignedTo, String assigneeName, Instant lastMessageAt, Instant createdAt) {}

    public record StaffTicketDetail(StaffTicketRow ticket, List<MessageView> messages) {}

    public record HourDto(@NotNull(message = "{required}") @Min(value = 1, message = "{day_of_week_min}") @Max(value = 7, message = "{day_of_week_max}") Integer dayOfWeek,
                          @NotBlank(message = "{required}") String open,
                          @NotBlank(message = "{required}") String close) {}

    /**
     * hours rỗng = chưa cài giờ làm việc (luôn trong giờ). Có hours thì bắt buộc timezone hợp lệ (vd. Asia/Ho_Chi_Minh).
     * zaloUrl chỉ nhận https và hotline chỉ nhận chữ số, dấu + ( ) . - và khoảng trắng: hai giá trị này thành href ở trang khách.
     */
    public record UpdateSettings(@Size(max = 64, message = "{text_max}") String timezone,
                                 @Size(max = 300, message = "{text_max}") String etaMessage,
                                 @Size(max = 300, message = "{text_max}")
                                 @Pattern(regexp = "^$|^\\s*https://[^\\s<>\"]+\\s*$", message = "{zalo_url_invalid}") String zaloUrl,
                                 @Size(max = 50, message = "{text_max}")
                                 @Pattern(regexp = "^$|^[0-9+().\\s-]*[0-9][0-9+().\\s-]*$", message = "{hotline_invalid}")
                                 String hotline,
                                 @Valid @Size(max = 50, message = "{support_hours_max}") List<HourDto> hours) {}

    public record SettingsView(String timezone, String etaMessage, String zaloUrl, String hotline, List<HourDto> hours) {}
}
