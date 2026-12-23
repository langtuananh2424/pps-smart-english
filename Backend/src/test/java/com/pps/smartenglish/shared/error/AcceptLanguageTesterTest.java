package com.pps.smartenglish.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Header Accept-Language lạ qua Tomcat thật (MockMvc tự phân tích header nên không chứng minh được), và chuỗi người dùng trong câu lỗi. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AcceptLanguageTesterTest {

    private final ErrorI18nConfig config = new ErrorI18nConfig();
    private final ErrorMessages messages = new ErrorMessages(config.messageSource());
    private Tomcat tomcat;

    @BeforeAll
    void start(@TempDir java.nio.file.Path dir) throws Exception {
        tomcat = new Tomcat();
        tomcat.setBaseDir(dir.toString());
        tomcat.setPort(0);
        tomcat.getConnector();
        var ctx = tomcat.addContext("", dir.toString());
        var resolver = config.localeResolver();
        Tomcat.addServlet(ctx, "locale", new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
                res.setCharacterEncoding("UTF-8");
                res.getWriter().write("message=" + messages.text(Msg.of("not_found"), resolver.resolveLocale(req)));
            }
        });
        ctx.addServletMappingDecoded("/", "locale");
        tomcat.start();
    }

    @AfterAll
    void stop() throws Exception {
        tomcat.stop();
        tomcat.destroy();
    }

    private String send(String acceptLanguage) throws IOException {
        try (var socket = new Socket("localhost", tomcat.getConnector().getLocalPort())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(("GET / HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nAccept-Language: " + acceptLanguage + "\r\n\r\n")
                    .getBytes(StandardCharsets.ISO_8859_1));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String english() {
        return "message=" + messages.text(Msg.of("not_found"), Locale.ENGLISH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "*", "fr-FR", ";;;,,,q=", "en;q=99999999999999999999", "../../etc/passwd", "{0}", "x-klingon", "_", "-", "ÿþ"})
    void strangeHeaderFallsBackToEnglish(String header) throws Exception {
        assertThat(send(header)).startsWith("HTTP/1.1 200").contains(english());
    }

    @Test
    void longHeaderIsAnsweredWithoutServerError() throws Exception {
        assertThat(send("a".repeat(6000))).startsWith("HTTP/1.1 200").contains(english());
        assertThat(send("zz-ZZ,".repeat(1000) + "vi")).startsWith("HTTP/1.1 200");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"vi|vi", "vi-VN,vi;q=0.9,en;q=0.8|vi", "VI-vn|vi", "en-GB|en", "fr,vi;q=0.5|vi", "en;q=0.2,vi;q=0.9|vi"})
    void supportedLanguageIsChosenByPriority(String header, String language) throws Exception {
        assertThat(send(header)).contains("message=" + messages.text(Msg.of("not_found"), Locale.of(language)));
    }

    @Test
    void userTextInArgumentsIsKeptLiterally() {
        String input = "{0} {1,number} '{' it's <b>x</b> ${7*7} %s";
        for (Locale l : new Locale[] {Locale.ENGLISH, Locale.of("vi")}) {
            assertThat(messages.text(Msg.of("question_answer_words", input, 1000), l)).contains(input).contains("1000");
        }
    }
}
