package com.pps.smartenglish.pronunciation.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Engine giả cho test và chạy local: mặc định mọi âm GOP 0 (điểm 100); test thay kết quả bằng respondWith. */
@Component
@ConditionalOnProperty(prefix = "app.pronunciation.engine", name = "mode", havingValue = "fake")
public class FakePhoneGopClient implements PhoneGopClient {

    private volatile BiFunction<byte[], String, PhoneGop> next;
    private volatile int calls;

    @Override
    public PhoneGop score(byte[] wav, String phones) throws PhoneGopException {
        calls++;
        var override = next;
        if (override != null) {
            PhoneGop r = override.apply(wav, phones);
            if (r == null) {
                throw new PhoneGopException("Fake engine failure", false, null);
            }
            return r;
        }
        List<PhoneGop.Phone> out = new ArrayList<>();
        for (String p : phones.split(" ")) {
            out.add(new PhoneGop.Phone(p, 0, null));
        }
        return new PhoneGop(out, 0, false, false, 1);
    }

    /** null trả về từ hàm = giả lỗi engine. Truyền null để về mặc định. */
    public void respondWith(BiFunction<byte[], String, PhoneGop> f) {
        this.next = f;
    }

    public int calls() {
        return calls;
    }

    public void reset() {
        next = null;
        calls = 0;
    }
}
