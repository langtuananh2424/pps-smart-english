package com.pps.smartenglish.provision.controller;

import com.pps.smartenglish.provision.dto.ProvisionDtos.Batch;
import com.pps.smartenglish.provision.dto.ProvisionDtos.CheckResult;
import com.pps.smartenglish.provision.dto.ProvisionDtos.CourseOption;
import com.pps.smartenglish.provision.dto.ProvisionDtos.PasswordReset;
import com.pps.smartenglish.provision.dto.ProvisionDtos.PasswordResetRequest;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Preview;
import com.pps.smartenglish.provision.excel.StudentSheetTemplate;
import com.pps.smartenglish.provision.service.StudentPasswordResetService;
import com.pps.smartenglish.provision.service.StudentProvisionService;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** FR-CLS-08 (D-206). Quyền student.provision kiểm ở SecurityConfig cho cả /api/admin/student-accounts/**. */
@RestController
@RequestMapping("/api/admin/student-accounts")
class StudentProvisionController {

    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final StudentProvisionService provision;
    private final StudentSheetTemplate template;
    private final StudentPasswordResetService passwordReset;

    StudentProvisionController(StudentProvisionService provision, StudentSheetTemplate template, StudentPasswordResetService passwordReset) {
        this.provision = provision;
        this.template = template;
        this.passwordReset = passwordReset;
    }

    @GetMapping("/template.xlsx")
    ResponseEntity<byte[]> template() {
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mau-nhap-hoc-vien.xlsx\"")
                .body(template.build());
    }

    @GetMapping("/courses")
    List<CourseOption> courses() {
        return provision.courses();
    }

    /** Chỉ đọc file, chưa kiểm theo lô, không ghi gì. */
    @PostMapping("/preview")
    Preview preview(@RequestParam(required = false) MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw ApiException.invalid("file", "student_file_required");
        }
        if (file.getSize() > provision.maxFileBytes()) { // chặn trước khi đọc vào RAM
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_file_too_large")
                    .message("import_file_too_large_kb", provision.maxFileBytes() / 1024);
        }
        return provision.preview(file.getBytes());
    }

    @PostMapping("/check")
    CheckResult check(@Valid @RequestBody Batch batch) {
        return provision.check(batch);
    }

    /** Mật khẩu tạm (nếu có) chỉ nằm trong body này: cấm mọi bộ đệm lưu lại. */
    @PostMapping
    ResponseEntity<CheckResult> confirm(@Valid @RequestBody Batch batch, Authentication auth) {
        CheckResult result = provision.confirm(CurrentUser.id(auth), batch);
        return ResponseEntity.status(result.written() ? HttpStatus.CREATED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore()).body(result);
    }

    /** D-208: cấp lại mật khẩu tạm theo tên đăng nhập. Mật khẩu chỉ nằm trong body này. */
    @PostMapping("/reset-password")
    ResponseEntity<PasswordReset> resetPassword(@Valid @RequestBody PasswordResetRequest req) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(passwordReset.reset(req.username()));
    }
}
