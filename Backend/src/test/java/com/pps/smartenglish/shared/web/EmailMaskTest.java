package com.pps.smartenglish.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailMaskTest {

    @Test
    void masksLocalPartOnly() {
        assertThat(EmailMask.mask("lananh@gmail.com")).isEqualTo("la***@gmail.com");
        assertThat(EmailMask.mask("lan@x.vn")).isEqualTo("la***@x.vn");
        assertThat(EmailMask.mask("la@x.vn")).isEqualTo("l***@x.vn");
        assertThat(EmailMask.mask("l@x.vn")).isEqualTo("l***@x.vn");
        assertThat(EmailMask.mask("@x.vn")).isEqualTo("***@x.vn");
        assertThat(EmailMask.mask("lan.anh")).isEqualTo("lan.anh");
        assertThat(EmailMask.mask("")).isEmpty();
        assertThat(EmailMask.mask(null)).isNull();
    }
}
