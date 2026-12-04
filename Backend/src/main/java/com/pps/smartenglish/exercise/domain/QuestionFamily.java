package com.pps.smartenglish.exercise.domain;

/** Nhóm dạng câu hỏi dùng cho thống kê và bộ lọc (D-193); thứ tự khai báo là thứ tự hiển thị. */
public enum QuestionFamily {
    CONNECTIVE("Từ nối"),
    GRAMMAR("Ngữ pháp"),
    CHOICE_FILL("Trắc nghiệm và điền"),
    VOCABULARY("Từ vựng"),
    LISTENING("Nghe"),
    WRITING("Viết"),
    SPEAKING("Nói"),
    IELTS("IELTS");

    private final String label;

    QuestionFamily(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
