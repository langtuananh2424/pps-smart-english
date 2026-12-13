package com.pps.smartenglish.provision.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class ProvisionWebConfig implements WebMvcConfigurer {

    private final ObjectMapper mapper;

    ProvisionWebConfig(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        converters.add(0, new BatchBodyConverter(mapper));
    }
}
