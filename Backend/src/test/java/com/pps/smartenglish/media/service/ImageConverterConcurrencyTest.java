package com.pps.smartenglish.media.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.shared.error.ApiException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Hết chỗ đổi ảnh thì trả 429 (ApiException, không phải InvalidImageException nên nơi gọi không xóa file tạm). */
class ImageConverterConcurrencyTest {

    @Test
    void rejectsWhenBusyAndWorksAgainAfterwards() throws Exception {
        var image = new MediaProperties.Image(10_485_760, 1600, 80, 70, 307_200, 40_000_000, 2, Duration.ofMillis(50));
        var converter = new ImageConverter(new MediaProperties(image, null, null, null, 20, 1, null, null, null, false));
        var slots = (Semaphore) ReflectionTestUtils.getField(converter, "slots");
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", out);

        slots.acquire(2);
        var error = assertThrows(ApiException.class, () -> converter.convert(out.toByteArray()));
        assertEquals("rate_limited", error.getCode());
        slots.release(2);
        assertEquals(10, converter.convert(out.toByteArray()).width());
        assertEquals(2, slots.availablePermits());
    }
}
