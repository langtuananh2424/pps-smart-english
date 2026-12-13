package com.pps.smartenglish.provision.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Batch;
import com.pps.smartenglish.shared.error.ApiException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

/**
 * Trần dung lượng cho thân lô học viên: mapper mặc định của Spring đọc hết thân dù lớn bao nhiêu, còn @Size chỉ kiểm sau khi
 * đã dựng xong đối tượng. 500 dòng hợp lệ chưa tới 300 KB nên trần 1 MB đủ rộng.
 */
class BatchBodyConverter extends MappingJackson2HttpMessageConverter {

    static final long MAX_BYTES = 1024 * 1024;

    BatchBodyConverter(ObjectMapper appMapper) {
        super(appMapper);
    }

    @Override
    public boolean canRead(Class<?> clazz, MediaType mediaType) {
        return Batch.class == clazz && super.canRead(clazz, mediaType);
    }

    @Override
    public boolean canRead(Type type, Class<?> contextClass, MediaType mediaType) {
        return Batch.class == type && super.canRead(type, contextClass, mediaType);
    }

    @Override
    public boolean canWrite(Class<?> clazz, MediaType mediaType) {
        return false;
    }

    @Override
    public boolean canWrite(Type type, Class<?> clazz, MediaType mediaType) {
        return false;
    }

    @Override
    public Object read(Type type, Class<?> contextClass, HttpInputMessage input) throws IOException {
        if (input.getHeaders().getContentLength() > MAX_BYTES) {
            throw tooLarge();
        }
        return super.read(type, contextClass, new HttpInputMessage() {
            @Override
            public InputStream getBody() throws IOException {
                return new Limited(input.getBody());
            }

            @Override
            public HttpHeaders getHeaders() {
                return input.getHeaders();
            }
        });
    }

    private static ApiException tooLarge() {
        return new ApiException(HttpStatus.BAD_REQUEST, "provision_too_large", "Danh sách quá lớn, tối đa 500 học viên mỗi lần");
    }

    /** Thân chunked không có Content-Length: đếm khi đọc và dừng ngay khi vượt trần. */
    private static final class Limited extends FilterInputStream {
        private long left = MAX_BYTES;

        Limited(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int b = super.read();
            if (b >= 0) {
                spend(1);
            }
            return b;
        }

        @Override
        public int read(byte[] buf, int off, int len) throws IOException {
            int n = super.read(buf, off, len);
            if (n > 0) {
                spend(n);
            }
            return n;
        }

        private void spend(long n) {
            left -= n;
            if (left < 0) {
                throw tooLarge();
            }
        }
    }
}
