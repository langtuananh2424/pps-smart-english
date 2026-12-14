package com.pps.smartenglish.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** API khu Học viên: cần quyền learn.access (FR-ADM-04, D-186). Gắn ở lớp hoặc method; method thắng lớp. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface LearnerApi {
}
