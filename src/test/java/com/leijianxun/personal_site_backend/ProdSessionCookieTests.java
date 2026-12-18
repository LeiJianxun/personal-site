package com.leijianxun.personal_site_backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import jakarta.servlet.ServletContext;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@ActiveProfiles("prod")
public class ProdSessionCookieTests {

    @Autowired
    RestTestClient client;

    @Test
    void sessionCookieIsSecure() {
        var result = client.get().uri("/api/auth/csrf")
                .exchange()
                .expectStatus().isOk()
                .expectCookie().secure("JSESSIONID", true)
                .expectCookie().httpOnly("JSESSIONID", true)
                .expectCookie().path("JSESSIONID", "/")
                .expectCookie().sameSite("JSESSIONID", "Lax")
                .returnResult();

        var cookie = result.getResponseCookies().getFirst("JSESSIONID");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getDomain()).isNull();
    }

    @Test
    void sessionTimeoutIsThirtyMinutes(@Autowired ServletContext context) {
        assertThat(context.getSessionTimeout()).isEqualTo(30);
    }

    @Test
    void invalidSessionCannotAccessAdmin() {
        client.get().uri("/api/admin/me")
                .header("Accept", "application/json")
                .header("Cookie", "JSESSIONID=invalid-session")
                .exchange()
                .expectStatus().isUnauthorized();
    }

}
