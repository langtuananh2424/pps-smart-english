package com.pps.smartenglish.pronunciation.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PronunciationProperties.class)
class PronunciationConfig {}
