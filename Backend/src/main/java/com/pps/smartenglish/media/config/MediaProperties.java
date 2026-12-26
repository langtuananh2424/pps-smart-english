package com.pps.smartenglish.media.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** app.media.* (D-134, D-138): mọi con số là cấu hình, chỉnh bằng biến môi trường, không sửa code. */
@ConfigurationProperties(prefix = "app.media")
public record MediaProperties(@DefaultValue Image image,
                              @DefaultValue Video video,
                              @DefaultValue LessonVideo lessonVideo,
                              @DefaultValue External external,
                              @DefaultValue("20") int maxPerQuestion,
                              @DefaultValue("1") int maxImagesPerChoice,
                              @DefaultValue("120m") Duration urlTtl,
                              @DefaultValue("15m") Duration uploadTtl,
                              @DefaultValue("24h") Duration expireAfter,
                              @DefaultValue("true") boolean cleanupEnabled) {

    /** D-156: video làm đề tải thẳng lên kho, chỉ mp4; maxBytes mặc định 100 MB. */
    public record Video(@DefaultValue("104857600") long maxBytes) {
        public Video {
            if (maxBytes <= 0) {
                throw new IllegalArgumentException("app.media.video.max-bytes must be positive");
            }
        }
    }

    /** D-171: video bài giảng tải thẳng lên kho, chỉ mp4; maxBytes mặc định 300 MB. */
    public record LessonVideo(@DefaultValue("314572800") long maxBytes) {
        public LessonVideo {
            if (maxBytes <= 0) {
                throw new IllegalArgumentException("app.media.lesson-video.max-bytes must be positive");
            }
        }
    }

    /**
     * PR 7d (D-204 Q1): máy chủ tải ảnh, audio từ link ngoài một lần. Hết totalTimeout thì hủy kết nối dù máy chủ ngoài vẫn nhỏ giọt dữ liệu.
     * maxBytes: trần khi tải (ảnh còn chịu thêm image.maxUploadBytes). maxRedirects: số lần chuyển hướng tối đa, mỗi lần kiểm lại địa chỉ.
     */
    public record External(@DefaultValue("5s") Duration connectTimeout,
                           @DefaultValue("10s") Duration readTimeout,
                           @DefaultValue("30s") Duration totalTimeout,
                           @DefaultValue("3") int maxRedirects,
                           @DefaultValue("20971520") long maxBytes) {
        public External {
            if (maxBytes <= 0 || maxRedirects < 0 || connectTimeout.isNegative() || connectTimeout.isZero() || readTimeout.isNegative()
                    || readTimeout.isZero() || totalTimeout.isNegative() || totalTimeout.isZero()) {
                throw new IllegalArgumentException("app.media.external.* must be positive");
            }
        }
    }

    /**
     * targetBytes: vượt thì hạ chất lượng xuống fallbackQuality. maxPixels chống ảnh bom nén.
     * maxConcurrent: số ảnh đổi cùng lúc (mỗi ảnh tốn hàng trăm MB heap); hết chỗ sau queueTimeout thì trả 429.
     */
    public record Image(@DefaultValue("10485760") long maxUploadBytes,
                        @DefaultValue("1600") int maxEdgePx,
                        @DefaultValue("80") int quality,
                        @DefaultValue("70") int fallbackQuality,
                        @DefaultValue("307200") long targetBytes,
                        @DefaultValue("40000000") long maxPixels,
                        @DefaultValue("2") int maxConcurrent,
                        @DefaultValue("2s") Duration queueTimeout) {

        @ConstructorBinding
        public Image {
            if (maxConcurrent <= 0 || queueTimeout.isNegative()) {
                throw new IllegalArgumentException("app.media.image.max-concurrent/queue-timeout are invalid");
            }
        }

        public Image(long maxUploadBytes, int maxEdgePx, int quality, int fallbackQuality, long targetBytes, long maxPixels) {
            this(maxUploadBytes, maxEdgePx, quality, fallbackQuality, targetBytes, maxPixels, 2, Duration.ofSeconds(2));
        }
    }
}
