package com.pps.smartenglish.shared.storage;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.net.ServerSocket;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkException;

/** Kho treo (nhận kết nối rồi im lặng) không được giữ luồng quá hạn tổng. */
class S3ObjectStorageTimeoutTest {

    @Test
    void apiCallsGiveUpWhenTheServerHangs() throws Exception {
        try (var hanging = new ServerSocket(0)) { // không accept: kết nối nằm trong backlog, không bao giờ trả lời
            String url = "http://127.0.0.1:" + hanging.getLocalPort();
            var s3 = new S3ObjectStorage(url, url, "k", "s", "b", Duration.ofMillis(500), Duration.ofSeconds(2));
            assertTimeoutPreemptively(Duration.ofSeconds(20), () -> assertThrows(SdkException.class, () -> s3.head("x")));
        }
    }
}
