package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.profile.dto.QaContentDtos.QaConfigView;
import com.pps.smartenglish.profile.dto.QaContentDtos.UpdateQaConfig;
import com.pps.smartenglish.profile.service.QaContentService;
import com.pps.smartenglish.shared.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** #130, FR-GOAL-01: Phòng Đào tạo sửa chữ của bộ Q&A và bảng quy đổi trình độ tự chọn (cms.content qua /api/admin/cms/**). */
@RestController
@RequestMapping("/api/admin/cms/qa")
class CmsQaController {

    private final QaContentService service;

    CmsQaController(QaContentService service) {
        this.service = service;
    }

    @GetMapping
    QaConfigView get() {
        return service.config();
    }

    @PutMapping
    QaConfigView update(Authentication auth, @Valid @RequestBody UpdateQaConfig req) {
        return service.update(CurrentUser.id(auth), req);
    }

    /** Về bản mặc định. */
    @DeleteMapping
    QaConfigView reset() {
        return service.reset();
    }
}
