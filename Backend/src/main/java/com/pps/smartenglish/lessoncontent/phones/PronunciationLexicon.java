package com.pps.smartenglish.lessoncontent.phones;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** FR-AI-05 (D-237): nguồn chuỗi âm đích của cụm từ. Tách interface để đổi từ điển (ví dụ khi đổi mô hình, D-236) không đụng nơi dùng. */
public interface PronunciationLexicon {

    /** Chuỗi âm ARPAbet không dấu nhấn, cách nhau một dấu cách; rỗng nếu cụm không có từ nào hoặc có từ không tra được. */
    Optional<String> phonesFor(String phrase);

    /** Như trên cho nhiều cụm trong một lượt đọc từ điển; cụm không tra được thì không có trong kết quả. */
    Map<String, String> phonesFor(Collection<String> phrases);
}
