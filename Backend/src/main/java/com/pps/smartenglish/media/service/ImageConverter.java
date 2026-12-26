package com.pps.smartenglish.media.service;

import com.pps.smartenglish.media.config.MediaProperties;
import com.sksamuel.scrimage.ImmutableImage;
import com.sksamuel.scrimage.webp.WebpWriter;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import com.pps.smartenglish.shared.error.Msg;
import java.io.ByteArrayInputStream;
import org.springframework.stereotype.Component;

/**
 * D-134: ảnh tải lên -> WebP, cạnh dài tối đa maxEdgePx (không phóng to), không EXIF (ghi lại từ điểm ảnh nên metadata
 * rơi mất; hướng xoay EXIF được áp dụng khi đọc). Ảnh PNG/GIF (thường là chữ, biểu đồ) thử lossless trước; vượt targetBytes
 * thì lossy chất lượng quality, vẫn vượt thì fallbackQuality.
 */
@Component
public class ImageConverter {

    public record Converted(byte[] webp, int width, int height) {}

    /** Ảnh không đọc được hoặc quá lớn; msg là câu cho người dùng, error.code do nơi gọi quyết định. */
    public static class InvalidImageException extends RuntimeException {
        private final transient Msg msg;

        InvalidImageException(Msg msg) {
            super(msg.toString());
            this.msg = msg;
        }

        public Msg msg() {
            return msg;
        }
    }

    private final MediaProperties.Image cfg;

    private final Semaphore slots;

    ImageConverter(MediaProperties props) {
        this.cfg = props.image();
        this.slots = new Semaphore(cfg.maxConcurrent(), true);
    }

    /** Hết chỗ ném 429 (không phải InvalidImageException) để nơi gọi giữ file tạm cho người dùng thử lại. */
    public Converted convert(byte[] source) {
        requireSaneSize(source);
        acquire();
        try {
            return decodeAndEncode(source);
        } finally {
            slots.release();
        }
    }

    private void acquire() {
        try {
            if (slots.tryAcquire(cfg.queueTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        throw ApiException.rateLimited(5);
    }

    private Converted decodeAndEncode(byte[] source) {
        ImmutableImage image;
        try {
            image = ImmutableImage.loader().fromBytes(source);
        } catch (IOException | RuntimeException e) {
            throw new InvalidImageException(Msg.of("image_unreadable"));
        }
        // max() của Scrimage phóng to ảnh nhỏ nên chỉ gọi khi ảnh thật sự vượt giới hạn
        if (Math.max(image.width, image.height) > cfg.maxEdgePx()) {
            image = image.max(cfg.maxEdgePx(), cfg.maxEdgePx());
        }
        byte[] out = null;
        try {
            if (isLossless(source)) {
                out = image.bytes(WebpWriter.DEFAULT.withLossless());
            }
            if (out == null || out.length > cfg.targetBytes()) {
                out = image.bytes(WebpWriter.DEFAULT.withQ(cfg.quality()));
            }
            if (out.length > cfg.targetBytes()) {
                out = image.bytes(WebpWriter.DEFAULT.withQ(cfg.fallbackQuality()));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write the WebP image", e);
        }
        return new Converted(out, image.width, image.height);
    }

    /** Đọc kích thước từ header trước khi giải mã đầy đủ để chặn ảnh bom nén (vài chục nghìn px mỗi cạnh). */
    private void requireSaneSize(byte[] source) {
        long[] webp = webpSize(source);
        if (webp != null) {
            if (webp[0] * webp[1] > cfg.maxPixels()) {
                throw new InvalidImageException(Msg.of("image_dimensions_too_large", cfg.maxPixels()));
            }
            return;
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new InvalidImageException(Msg.of("image_format_unsupported"));
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > cfg.maxPixels()) {
                    throw new InvalidImageException(Msg.of("image_dimensions_too_large", cfg.maxPixels()));
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new InvalidImageException(Msg.of("image_unreadable"));
        }
    }

    /** ImageIO không đọc được WebP nên lấy rộng x cao từ header (VP8, VP8L, VP8X); null nếu không phải WebP hợp lệ. */
    private static long[] webpSize(byte[] b) {
        if (b.length < 30 || b[0] != 'R' || b[1] != 'I' || b[2] != 'F' || b[3] != 'F' || b[8] != 'W' || b[9] != 'E' || b[10] != 'B' || b[11] != 'P') {
            return null;
        }
        String kind = new String(b, 12, 4, java.nio.charset.StandardCharsets.US_ASCII);
        return switch (kind) {
            case "VP8 " -> new long[] {le(b, 26, 2) & 0x3FFF, le(b, 28, 2) & 0x3FFF};
            case "VP8L" -> {
                long bits = le(b, 21, 4);
                yield new long[] {(bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1};
            }
            case "VP8X" -> new long[] {le(b, 24, 3) + 1, le(b, 27, 3) + 1};
            default -> null;
        };
    }

    private static long le(byte[] b, int off, int n) {
        long v = 0;
        for (int i = n - 1; i >= 0; i--) {
            v = (v << 8) | (b[off + i] & 0xFF);
        }
        return v;
    }

    /** PNG hoặc GIF theo chữ ký file. */
    private static boolean isLossless(byte[] b) {
        boolean png = b.length > 4 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean gif = b.length > 3 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F';
        return png || gif;
    }
}
