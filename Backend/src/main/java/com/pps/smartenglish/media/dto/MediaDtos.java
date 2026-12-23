package com.pps.smartenglish.media.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;

public final class MediaDtos {

    private MediaDtos() {}

    /** fileName (tùy chọn, PR 7d): tên file gốc để tìm trong thư viện media; máy chủ bỏ đường dẫn và cắt còn 255 ký tự. */
    public record UploadRequest(@NotBlank(message = "{not_blank}") String contentType, @Size(max = 1000, message = "{text_max}") String fileName) {}

    /** Quyền tải lên: POST multipart tới url với các fields đặt trước field `file`; xong gọi complete. */
    public record UploadPermit(Long assetId, String url, Map<String, String> fields, long maxBytes, String contentType,
                               Instant expiresAt) {}

    /** Ảnh dùng được: url ký có hạn, không bao giờ lộ key thô (NFR-SEC-02). */
    public record MediaFile(Long id, String url, int width, int height) {}

    /**
     * PR 7d: một mục của thư viện media. code "M{id}" để chép vào Excel/JSON nhập hàng loạt. url: link xem trước có hạn (null với YOUTUBE,
     * client nhúng bằng youtubeId). sourceUrl: link ngoài đã được tải về (nếu có).
     */
    public record LibraryItem(Long id, String code, String kind, String mime, String originalName, Long sizeBytes, Integer width,
                              Integer height, Integer durationMs, String youtubeId, String sourceUrl, Instant createdAt, String url) {}

    /** url: link YouTube, hoặc link https tới ảnh/audio để máy chủ tải về một lần. durationSec: độ dài video YouTube (D-159). */
    public record ExternalRequest(@NotBlank(message = "{not_blank}") @Size(max = 2000, message = "{text_max}") String url, @Size(max = 1000, message = "{text_max}") String name,
                                  @Min(value = 1, message = "{number_min}") @Max(value = 86400, message = "{number_max}") Integer durationSec) {}

    /** Đổi tên hiển thị trong thư viện; máy chủ cắt khoảng trắng hai đầu rồi kiểm 1..200 ký tự (size ở đây chỉ chặn body quá lớn). */
    public record RenameRequest(@NotBlank(message = "{not_blank}") @Size(max = 1000, message = "{text_max}") String name) {}
}
