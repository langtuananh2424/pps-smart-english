package com.pps.smartenglish.lessoncontent.phones;

/**
 * Kết quả tra phát âm của một cụm từ (FR-AI-05).
 *
 * @param phones         chuỗi âm chấm điểm; từ D-242 là token IPA espeak cách nhau một dấu cách ("h ə l oʊ"), CmuDict vẫn trả
 *                       ARPAbet không dấu nhấn cho migration cũ (V85, V88)
 * @param stressedPhones ARPAbet còn số dấu nhấn CMUdict, từ cách nhau " | " (ví dụ "HH AH0 L OW1"), chỉ để web dựng phiên âm IPA
 *                       hiển thị (D-241); null khi từ không có trong CMUdict
 */
public record Pronunciation(String phones, String stressedPhones) {}
