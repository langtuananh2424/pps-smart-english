package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.catalog.dto.DeletePreview;
import com.pps.smartenglish.catalog.service.ContentRoot;
import com.pps.smartenglish.catalog.service.ContentTreeDeleter;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.PathId;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-ADM-01/02: xem trước xóa cả nhánh (số mục sẽ xóa, lý do bị chặn). Cùng quyền cms.content với các DELETE. */
@RestController
@RequestMapping("/api/admin/cms")
class CmsDeletePreviewController {

    private final ContentTreeDeleter deleter;

    CmsDeletePreviewController(ContentTreeDeleter deleter) {
        this.deleter = deleter;
    }

    @GetMapping("/{kind}/{id}/delete-preview")
    DeletePreview preview(@PathVariable String kind, @PathVariable String id) {
        ContentRoot root = ContentRoot.ofPath(kind);
        if (root == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found", "Không tìm thấy");
        }
        return deleter.preview(root, PathId.parse(id, root.notFoundCode, root.notFoundMessage));
    }
}
