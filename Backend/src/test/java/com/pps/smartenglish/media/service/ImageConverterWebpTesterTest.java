package com.pps.smartenglish.media.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.media.config.MediaProperties;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Tester D-196: header WebP giả, cắt cụt, quá ngắn, bọc VP8X để né kiểm tra số điểm ảnh. Dùng cwebp/dwebp thật của Scrimage. */
class ImageConverterWebpTesterTest {

    private static ImageConverter converter(long maxPixels) {
        return new ImageConverter(new MediaProperties(new MediaProperties.Image(10_485_760, 1600, 80, 70, 307_200, maxPixels),
                new MediaProperties.Video(104_857_600), new MediaProperties.LessonVideo(314_572_800), MediaPropertiesFixtures.EXTERNAL, 20, 1,
                Duration.ofMinutes(120), Duration.ofMinutes(15), Duration.ofHours(24), false));
    }

    private static byte[] png(int w, int h) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    /** WebP lossless (VP8L) thật: ảnh đen một màu nên rất nhỏ dù nhiều điểm ảnh, đúng kiểu bom nén. */
    private static byte[] losslessWebp(int w, int h) throws Exception {
        byte[] b = converter(Long.MAX_VALUE).convert(png(w, h)).webp();
        assertEquals("VP8L", new String(b, 12, 4, StandardCharsets.US_ASCII), "cần VP8L để dựng ca thử");
        return b;
    }

    private static ByteBuffer le(int n) {
        return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
    }

    /** Bọc chunk ảnh (bắt đầu ở byte 12 của file WebP đơn giản) trong container VP8X khai canvas w x h. */
    private static byte[] wrapVp8x(byte[] simple, int canvasW, int canvasH) {
        byte[] imageChunk = Arrays.copyOfRange(simple, 12, simple.length);
        var vp8x = le(18).put("VP8X".getBytes(StandardCharsets.US_ASCII)).putInt(10).put((byte) 0).put(new byte[3]);
        vp8x.put((byte) ((canvasW - 1) & 0xFF)).put((byte) (((canvasW - 1) >> 8) & 0xFF)).put((byte) (((canvasW - 1) >> 16) & 0xFF));
        vp8x.put((byte) ((canvasH - 1) & 0xFF)).put((byte) (((canvasH - 1) >> 8) & 0xFF)).put((byte) (((canvasH - 1) >> 16) & 0xFF));
        int riffSize = 4 + 18 + imageChunk.length;
        return le(8 + riffSize).put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(riffSize)
                .put("WEBP".getBytes(StandardCharsets.US_ASCII)).put(vp8x.array()).put(imageChunk).array();
    }

    @Test
    void losslessBombIsRejectedFromItsHeader() throws Exception {
        byte[] bomb = losslessWebp(2000, 2000); // 4M điểm ảnh
        assertThrows(ImageConverter.InvalidImageException.class, () -> converter(1_000_000).convert(bomb));
    }

    @Test
    void vp8xCanvasThatLiesAboutTheFrameSizeIsNotDecodedPastMaxPixels() throws Exception {
        byte[] forged = wrapVp8x(losslessWebp(2000, 2000), 10, 10); // canvas 10x10 nhưng khung bên trong 2000x2000
        var c = converter(1_000_000);
        assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
            try {
                var out = c.convert(forged);
                // nếu bộ giải mã chịu đọc thì kích thước thật không được vượt giới hạn
                assertTrue((long) out.width() * out.height() <= 1_000_000, "giải mã " + out.width() + "x" + out.height() + " vượt maxPixels");
            } catch (ImageConverter.InvalidImageException expected) {
                // từ chối là đúng
            }
        });
    }

    @Test
    void truncatedWebpIsRejectedCleanly() throws Exception {
        byte[] ok = losslessWebp(400, 300);
        for (int len : new int[] {12, 16, 29, 30, 40, ok.length / 2}) {
            byte[] cut = Arrays.copyOf(ok, len);
            assertThrows(ImageConverter.InvalidImageException.class, () -> converter(40_000_000).convert(cut), "độ dài " + len);
        }
    }

    @Test
    void riffWebpWithUnknownChunkIsRejected() {
        byte[] b = le(40).put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(32).put("WEBPALPH".getBytes(StandardCharsets.US_ASCII)).array();
        assertThrows(ImageConverter.InvalidImageException.class, () -> converter(40_000_000).convert(b));
    }

    @Test
    void vp8HeaderWithGarbageBodyIsRejected() {
        // header VP8 hợp lệ (keyframe, 10x10) nhưng thân là rác
        var b = le(64).put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(56).put("WEBPVP8 ".getBytes(StandardCharsets.US_ASCII))
                .putInt(44).put(new byte[] {0x10, 0x02, 0x00, (byte) 0x9d, 0x01, 0x2a}).putShort((short) 10).putShort((short) 10);
        byte[] bytes = b.array();
        Arrays.fill(bytes, 30, bytes.length, (byte) 0x5a);
        assertThrows(ImageConverter.InvalidImageException.class, () -> converter(40_000_000).convert(bytes));
    }

    @Test
    void pngDeclaredAsWebpIsStillJudgedByItsBytes() throws Exception {
        // content-type chỉ là lời khai: file PNG vẫn được đổi đúng, file chữ vẫn bị từ chối
        assertEquals(64, converter(40_000_000).convert(png(64, 48)).width());
        assertThrows(ImageConverter.InvalidImageException.class,
                () -> converter(40_000_000).convert("RIFF....WEBPVP8 not really".getBytes(StandardCharsets.US_ASCII)));
    }
}
