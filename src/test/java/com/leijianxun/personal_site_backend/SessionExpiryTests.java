package com.leijianxun.personal_site_backend;

import jakarta.servlet.ServletContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;

import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.servlet.session.timeout=1m"
)
@AutoConfigureRestTestClient
@ActiveProfiles("prod")
public class SessionExpiryTests {

    @Autowired
    RestTestClient client;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder encoder;

    @Test
    void sessionTimeoutIsOneMinute(@Autowired ServletContext context) {
        assertThat(context.getSessionTimeout()).isEqualTo(1);
    }

    @Test
    void adminSessionExpiresAfterInactivity() throws InterruptedException {
        var result = client.get().uri("/login")
                .exchange()
                .expectStatus().isOk()
                .expectCookie().exists("JSESSIONID")
                .expectBody(String.class)
                .returnResult();

        var html = result.getResponseBody();
        assertThat(html).isNotNull();

        var matcher = Pattern.compile(
                "<input\\b(?=[^>]*\\sname=\"_csrf\")[^>]*\\svalue=\"([^\"]*)\""
        ).matcher(html);

        assertThat(matcher.find()).isTrue();

        String csrfToken = matcher.group(1);
        assertThat(csrfToken).isNotBlank();

        var cookie = result.getResponseCookies().getFirst("JSESSIONID");
        assertThat(cookie).isNotNull();

        String sessionId = cookie.getValue();
        assertThat(sessionId).isNotBlank();

        client.get().uri("/api/admin/me")
                .header("Accept", "application/json")
                .header("Cookie", "JSESSIONID=" + sessionId)
                .exchange()
                .expectStatus().isUnauthorized();

        String username = "expiry_" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();

        int rows = jdbc.sql("""
        INSERT INTO users (username, password_hash, role)
        VALUES (:username, :hash, 'ADMIN')
        """)
                .param("username", username)
                .param("hash", encoder.encode(password))
                .update();

        try {
            assertThat(rows).isEqualTo(1);
            var form = new LinkedMultiValueMap<String, String>();
            form.add("username", username);
            form.add("password", password);
            form.add("_csrf", csrfToken);

            var login = RestTestClient.bindToServer(new JdkClientHttpRequestFactory())
                    .build().post().uri(result.getUrl())
                    .header("Cookie", "JSESSIONID=" + sessionId)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .exchange()
                    .expectStatus().isEqualTo(302)
                    .expectCookie().exists("JSESSIONID")
                    .returnResult();

            var loginCookie = login.getResponseCookies().getFirst("JSESSIONID");
            assertThat(loginCookie).isNotNull();

            String loggedInSessionId = loginCookie.getValue();
            assertThat(loggedInSessionId).isNotBlank()
                    .isNotEqualTo(sessionId);

            client.get().uri("/api/admin/me")
                    .header("Accept", "application/json")
                    .header("Cookie", "JSESSIONID=" + loggedInSessionId)
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.username").isEqualTo(username);

            Thread.sleep(65_000);

            client.get().uri("/api/admin/me")
                    .header("Accept", "application/json")
                    .header("Cookie", "JSESSIONID=" + loggedInSessionId)
                    .exchange()
                    .expectStatus().isUnauthorized();
        } finally {
            jdbc.sql("DELETE FROM users WHERE username = :username")
                    .param("username", username)
                    .update();
        }
    }

}
