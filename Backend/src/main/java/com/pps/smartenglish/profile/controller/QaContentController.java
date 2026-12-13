package com.pps.smartenglish.profile.controller;

import com.pps.smartenglish.profile.dto.QaContentDtos.QaContent;
import com.pps.smartenglish.profile.service.QaContentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** #130: chữ của bộ Q&A cho khách và học viên. Công khai vì khách cũng làm Q&A (D-55). */
@RestController
class QaContentController {

    private final QaContentService service;

    QaContentController(QaContentService service) {
        this.service = service;
    }

    @GetMapping("/api/qa/content")
    QaContent content() {
        return service.content();
    }
}
