package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.core.exc.StreamConstraintsException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.dto.ImportDtos.ConfirmImport;
import com.pps.smartenglish.shared.error.ApiException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

/**
 * Đọc thân bước xác nhận nhập hàng loạt (ConfirmImport) với cùng trần lồng, chuỗi, số như khi tải file JSON (PackageJson),
 * cộng trần dung lượng app.import.max-confirm-bytes. Mapper mặc định của Spring không giới hạn dung lượng và cho lồng tới 1000
 * cấp, nên gói độc hại sẽ đi vòng qua bước xác nhận nếu không có lớp này. Chỉ nhận ConfirmImport, mọi kiểu khác để converter thường.
 */
class ConfirmBodyConverter extends MappingJackson2HttpMessageConverter {

    private final long maxBytes;

    ConfirmBodyConverter(ObjectMapper appMapper, ImportProperties props) {
        super(strict(appMapper));
        this.maxBytes = props.maxConfirmBytes();
    }

    private static ObjectMapper strict(ObjectMapper appMapper) {
        ObjectMapper m = appMapper.copy(); // copy() nhân bản cả JsonFactory nên trần dưới đây không lan sang mapper chung
        // +1 vì gói nằm trong trường pkg của thân yêu cầu
        m.getFactory().setStreamReadConstraints(PackageJson.constraints(PackageJson.MAX_DEPTH + 1).build());
        return m;
    }

    @Override
    public boolean canRead(Class<?> clazz, MediaType mediaType) {
        return ConfirmImport.class == clazz && super.canRead(clazz, mediaType);
    }

    @Override
    public boolean canRead(Type type, Class<?> contextClass, MediaType mediaType) {
        return ConfirmImport.class == type && super.canRead(type, contextClass, mediaType);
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
        if (input.getHeaders().getContentLength() > maxBytes) { // chặn trước khi đọc byte nào
            throw tooLarge();
        }
        HttpInputMessage limited = new HttpInputMessage() {
            @Override
            public InputStream getBody() throws IOException {
                return new Limited(input.getBody(), maxBytes);
            }

            @Override
            public HttpHeaders getHeaders() {
                return input.getHeaders();
            }
        };
        try {
            return super.read(type, contextClass, limited);
        } catch (HttpMessageNotReadableException e) {
            if (e.getMostSpecificCause() instanceof StreamConstraintsException) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "import_json", "Gói gửi lên quá sâu hoặc có chuỗi, số quá dài");
            }
            throw e;
        }
    }

    private ApiException tooLarge() {
        return new ApiException(HttpStatus.BAD_REQUEST, "import_too_large", "Dữ liệu xác nhận quá lớn (tối đa " + maxBytes / 1024 + " KB)");
    }

    /** Thân gửi kiểu chunked không có Content-Length: đếm khi đọc và dừng ngay khi vượt trần. */
    private final class Limited extends FilterInputStream {
        private long left;

        Limited(InputStream in, long max) {
            super(in);
            this.left = max;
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
