package com.pps.smartenglish.lessoncontent.phones;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * FR-AI-05: nguồn phát âm của CMS (D-242). Chuỗi chấm điểm lấy từ espeak (khớp token mô hình lv-60); chuỗi có dấu nhấn để hiển thị
 * IPA vẫn lấy từ CMUdict (D-241) vì đó là cách ghi quen thuộc với người học (/əˈbaʊt/, không phải /ɐbˈaʊt/ của espeak). Hai chuỗi
 * độc lập: chỉ espeak quyết cụm có chấm được hay không.
 */
public final class ModelLexicon implements PronunciationLexicon {

    private final EspeakLexicon scoring;
    private final CmuDict display;

    public ModelLexicon(EspeakLexicon scoring, CmuDict display) {
        this.scoring = scoring;
        this.display = display;
    }

    public static ModelLexicon classpath() {
        return new ModelLexicon(EspeakLexicon.classpath(), CmuDict.classpath());
    }

    @Override
    public Map<String, Pronunciation> pronunciationsFor(Collection<String> phrases) {
        Map<String, String> phones = scoring.phonesFor(phrases);
        if (phones.isEmpty()) {
            return Map.of();
        }
        Map<String, Pronunciation> stressed = display.pronunciationsFor(phones.keySet());
        Map<String, Pronunciation> out = new HashMap<>();
        phones.forEach((phrase, p) -> {
            Pronunciation cmu = stressed.get(phrase);
            out.put(phrase, new Pronunciation(p, cmu == null ? null : cmu.stressedPhones()));
        });
        return out;
    }
}
