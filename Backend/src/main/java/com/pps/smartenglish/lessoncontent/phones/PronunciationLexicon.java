package com.pps.smartenglish.lessoncontent.phones;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** FR-AI-05 (D-237): nguồn chuỗi âm đích của cụm từ. Tách interface để đổi từ điển (ví dụ khi đổi mô hình, D-236) không đụng nơi dùng. */
public interface PronunciationLexicon {

    /** Chuỗi âm chấm và chuỗi có dấu nhấn (D-241) của nhiều cụm trong một lượt đọc từ điển; cụm không tra được thì không có trong kết quả. */
    Map<String, Pronunciation> pronunciationsFor(Collection<String> phrases);

    default Optional<Pronunciation> pronunciationFor(String phrase) {
        return phrase == null ? Optional.empty() : Optional.ofNullable(pronunciationsFor(List.of(phrase)).get(phrase));
    }

    /** Chuỗi âm ARPAbet không dấu nhấn, cách nhau một dấu cách; rỗng nếu cụm không có từ nào hoặc có từ không tra được. */
    default Optional<String> phonesFor(String phrase) {
        return pronunciationFor(phrase).map(Pronunciation::phones);
    }

    /** Như trên cho nhiều cụm trong một lượt đọc từ điển; cụm không tra được thì không có trong kết quả. */
    default Map<String, String> phonesFor(Collection<String> phrases) {
        Map<String, String> out = new HashMap<>();
        pronunciationsFor(phrases).forEach((k, v) -> out.put(k, v.phones()));
        return out;
    }
}
