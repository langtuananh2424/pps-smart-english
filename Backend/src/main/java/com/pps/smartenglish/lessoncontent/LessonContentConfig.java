package com.pps.smartenglish.lessoncontent;

import com.pps.smartenglish.lessoncontent.phones.CmuDict;
import com.pps.smartenglish.lessoncontent.phones.PronunciationLexicon;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(LessonContentProperties.class)
class LessonContentConfig {

    /** FR-AI-05 (D-237): từ điển phát âm Anh-Mỹ, đọc theo luồng mỗi lần tra (không giữ trong heap). */
    @Bean
    PronunciationLexicon pronunciationLexicon() {
        return CmuDict.classpath();
    }
}
