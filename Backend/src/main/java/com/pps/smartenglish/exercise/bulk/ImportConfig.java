package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(ImportProperties.class)
class ImportConfig implements WebMvcConfigurer {

    private final ObjectMapper mapper;
    private final ImportProperties props;

    ImportConfig(ObjectMapper mapper, ImportProperties props) {
        this.mapper = mapper;
        this.props = props;
    }

    /** Đứng đầu danh sách để thân ConfirmImport đi qua trần riêng trước khi tới converter JSON chung. */
    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        converters.add(0, new ConfirmBodyConverter(mapper, props));
    }
}
