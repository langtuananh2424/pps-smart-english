package com.pps.smartenglish.shared.security;

import com.pps.smartenglish.auth.service.AccountSetupService;
import com.pps.smartenglish.auth.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Thực thi @LearnerApi: quyền learn.access đọc từ DB mỗi lần gọi, lỗi 403 cùng envelope với Spring Security. */
@Configuration
public class LearnerApiInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    static final String PERMISSION = "learn.access";

    private final PermissionService permissions;
    private final SecurityErrorHandlers errors;
    private final AccountSetupService setup;

    LearnerApiInterceptor(PermissionService permissions, SecurityErrorHandlers errors, AccountSetupService setup) {
        this.permissions = permissions;
        this.errors = errors;
        this.setup = setup;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod hm) || !isLearnerApi(hm)) {
            return true;
        }
        Long userId = CurrentUser.idOrNull(SecurityContextHolder.getContext().getAuthentication());
        if (userId != null && permissions.has(userId, PERMISSION)) {
            if (!setup.pending(userId)) {
                return true;
            }
            errors.setupRequired(req, res);
            return false;
        }
        errors.handle(req, res, new AccessDeniedException(PERMISSION));
        return false;
    }

    /** Khu của handler: method thắng lớp. Dùng cả trong test quét route. */
    public static boolean isLearnerApi(HandlerMethod hm) {
        if (hm.hasMethodAnnotation(LearnerApi.class)) {
            return true;
        }
        return !hm.hasMethodAnnotation(AuthenticatedApi.class)
                && hm.getBeanType().isAnnotationPresent(LearnerApi.class);
    }

    public static boolean isAuthenticatedApi(HandlerMethod hm) {
        return hm.hasMethodAnnotation(AuthenticatedApi.class)
                || (!hm.hasMethodAnnotation(LearnerApi.class) && hm.getBeanType().isAnnotationPresent(AuthenticatedApi.class));
    }
}
