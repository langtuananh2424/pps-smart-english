package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.catalog.port.BankAccess;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CmsBankAccess implements BankAccess {

    private final QuestionBankRepository banks;
    private final PermissionService permissions;

    CmsBankAccess(QuestionBankRepository banks, PermissionService permissions) {
        this.banks = banks;
        this.permissions = permissions;
    }

    @Override
    public Scope scope() {
        Long id = CurrentUser.idOrNull(SecurityContextHolder.getContext().getAuthentication());
        Set<String> effective = id == null ? Set.of() : permissions.effective(id);
        return new Scope(effective.contains("cms.content"), effective.contains("cms.manage"));
    }

    @Override
    public void requireVisible(long bankId) {
        bank(bankId);
    }

    public QuestionBank bank(long id) {
        return bank(id, "bank_not_found");
    }

    public QuestionBank bank(long id, String notFound) {
        var scope = scope();
        return banks.findCmsBank(id, scope.content(), scope.manage())
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, notFound));
    }

    public QuestionBank lockBank(long id, String notFound) {
        banks.lockById(id);
        return bank(id, notFound);
    }

    @Override
    public List<Long> visibleIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        var scope = scope();
        return banks.findCmsIds(ids, scope.content(), scope.manage());
    }

    /** D-260: chỉ cms.manage đổi được cờ học thử (bộ mới coi là đang tắt); gửi lại đúng giá trị đang có thì được. */
    public void requireTrialChange(Boolean requested, boolean current) {
        if (requested != null && requested != current && !scope().manage()) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden");
        }
    }

    public void requireMode(String mode) {
        var scope = scope();
        if (QuestionBank.EXAM.equals(mode) ? !scope.manage() : !scope.content()) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden");
        }
    }
}
