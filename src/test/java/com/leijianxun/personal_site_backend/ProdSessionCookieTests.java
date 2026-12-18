package com.leijianxun.personal_site_backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@ActiveProfiles("prod")
public class ProdSessionCookieTests {

    @Autowired
    RestTestClient client;

    @Test
    void sessionCookieIsSecure() {
        client.get().uri("/login")
                .exchange()
                .expectStatus().isOk()
                .expectCookie().secure("JSESSIONID", true);
    }

}
