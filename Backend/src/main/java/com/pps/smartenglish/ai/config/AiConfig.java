package com.pps.smartenglish.ai.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({AiProperties.class, VideoReflexProperties.class, SpeakingReflexProperties.class, ReflexClipProperties.class})
class AiConfig {}
