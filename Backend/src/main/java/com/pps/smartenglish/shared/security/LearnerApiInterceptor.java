package com.pps.smartenglish.shared.security;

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

    LearnerApiInterceptor(PermissionService permissions, SecurityErrorHandlers errors) {
        this.permissions = permissions;
        this.errors = errors;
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
            return true;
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
