package com.pps.smartenglish.lessoncontent.phones;

/**
 * Kết quả tra phát âm của một cụm từ (FR-AI-05).
 *
 * @param phones         ARPAbet không dấu nhấn, dùng để chấm (D-236, D-237)
 * @param stressedPhones như phones nhưng giữ số dấu nhấn CMUdict và tách từ bằng " | " (ví dụ "HH AH0 L OW1"), chỉ để web dựng
 *                       phiên âm IPA hiển thị (D-241); null khi không biết dấu nhấn
 */
public record Pronunciation(String phones, String stressedPhones) {}
