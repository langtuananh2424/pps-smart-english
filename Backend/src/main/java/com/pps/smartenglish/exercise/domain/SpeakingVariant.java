package com.pps.smartenglish.exercise.domain;

import java.util.Arrays;

/**
 * Biến thể của SPEAKING (D-202). Biến thể null là câu nói tự do (part 1-3). AFTER_AUDIO nghe audio của nhóm rồi nộp bản ghi;
 * VIDEO_* là Video phản xạ: mỗi câu là một mốc 'at' trong video của nhóm. Tên VIDEO_* cũng là reflexType gửi engine chấm.
 */
public enum SpeakingVariant {
    AFTER_AUDIO("Nghe rồi ghi âm câu trả lời", false, null),
    VIDEO_SHORT("Video phản xạ · Câu ngắn", true, null),
    VIDEO_CUE("Video phản xạ · Cue card", true, "cue"),
    VIDEO_DISCUSS("Video phản xạ · Thảo luận", true, "instruction"),
    VIDEO_PICTURE("Video phản xạ · Tả tranh", true, null);

    private final String label;
    private final boolean video;
    private final String extraField;

    SpeakingVariant(String label, boolean video, String extraField) {
        this.label = label;
        this.video = video;
        this.extraField = extraField;
    }

    public String label() { return label; }

    /** Video phản xạ: câu thuộc nhóm có video. */
    public boolean video() { return video; }

    /** Trường văn bản bắt buộc riêng của biến thể (cue, instruction); null nếu không có. */
    public String extraField() { return extraField; }

    public static SpeakingVariant fromCode(String code) {
        return code == null ? null : Arrays.stream(values()).filter(v -> v.name().equals(code)).findFirst().orElse(null);
    }

    public static boolean isVideo(String code) {
        SpeakingVariant v = fromCode(code);
        return v != null && v.video;
    }

    public static boolean isAfterAudio(String code) {
        return AFTER_AUDIO.name().equals(code);
    }

    /** Tên các biến thể video, dùng cho truy vấn SQL (q.variant IN ...). */
    public static java.util.List<String> videoNames() {
        return Arrays.stream(values()).filter(v -> v.video).map(Enum::name).toList();
    }
}
