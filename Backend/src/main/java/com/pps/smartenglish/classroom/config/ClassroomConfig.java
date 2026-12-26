package com.pps.smartenglish.classroom.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AssignmentProperties.class)
class ClassroomConfig {}
