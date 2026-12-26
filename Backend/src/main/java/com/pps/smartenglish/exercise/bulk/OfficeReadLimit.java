package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.shared.error.ApiException;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** Trần số file Excel đọc cùng lúc (nhập câu hỏi và danh sách học viên dùng chung heap); hết chỗ từ chối ngay như Word. */
@Component
public class OfficeReadLimit {

    private final Semaphore excel;

    public OfficeReadLimit(ImportProperties props) {
        this.excel = new Semaphore(props.maxExcelReads());
    }

    public <T> T excel(Supplier<T> read) {
        if (!excel.tryAcquire()) {
            throw ApiException.rateLimited(5);
        }
        try {
            return read.get();
        } finally {
            excel.release();
        }
    }
}
