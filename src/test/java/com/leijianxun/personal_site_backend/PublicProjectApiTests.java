package com.leijianxun.personal_site_backend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 公开作品接口的端到端 HTTP 测试：应用监听随机端口，请求经过真实的 Tomcat、
 * Spring Security 过滤器链和 MySQL（Testcontainers）。
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class PublicProjectApiTests {

    @Autowired
    RestTestClient client;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void clearProjects() {
        jdbc.sql("DELETE FROM projects").update();
    }

    @Nested
    class WhenNoProjects {

        @Test
        void listAndStarReturnEmptyArrayForAnonymousVisitor() {
            client.get().uri("/api/projects").exchange()
                    .expectStatus().isOk()
                    .expectBody().json("[]");

            client.get().uri("/api/projects/star").exchange()
                    .expectStatus().isOk()
                    .expectBody().json("[]");
        }
    }

    @Nested
    class WithProjects {

        long personalSiteId;

        @BeforeEach
        void seed() {
            insert("personal-site", "个人作品站", true,
                    "[\"Next.js\",\"Spring Boot\"]",
                    "# 个人作品站\n\n[演示视频](/videos/portfolio-demo.mp4)",
                    "[{\"label\":\"GitHub\",\"href\":\"https://github.com/example/personal-site\"}]");
            insert("draft-like-plain", "非精选作品", false, null, "正文", null);
            insert("中文-slug", "中文路径作品", false, "[]", "中文正文", null);
            personalSiteId = jdbc.sql("SELECT id FROM projects WHERE slug = 'personal-site'")
                    .query(Long.class).single();
        }

        @Test
        void listReturnsSummaryFieldsOnly() {
            client.get().uri("/api/projects").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.length()").isEqualTo(3)
                    .jsonPath("$[0].slug").isEqualTo("personal-site")
                    .jsonPath("$[0].stack[1]").isEqualTo("Spring Boot")
                    // 列表不返回正文和链接，避免首页拉取大字段
                    .jsonPath("$[0].bodyMarkdown").doesNotExist()
                    .jsonPath("$[0].links").doesNotExist()
                    // stack 为 NULL 时列表返回空数组，前端无需判空
                    .jsonPath("$[1].stack.length()").isEqualTo(0);
        }

        @Test
        void starReturnsOnlyStarredProjects() {
            client.get().uri("/api/projects/star").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.length()").isEqualTo(1)
                    .jsonPath("$[0].slug").isEqualTo("personal-site");
        }

        @Test
        void detailBySlugReturnsMarkdownAndLinks() {
            client.get().uri("/api/projects/by-slug/{slug}", "personal-site").exchange()
                    .expectStatus().isOk()
                    .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(personalSiteId)
                    .jsonPath("$.title").isEqualTo("个人作品站")
                    .jsonPath("$.bodyMarkdown").value(String.class,
                            body -> assertThat(body).contains("/videos/portfolio-demo.mp4"))
                    .jsonPath("$.links[0].label").isEqualTo("GitHub");
        }

        @Test
        void detailBySlugSupportsUrlEncodedNonAsciiSlug() {
            // uri 模板会把中文编码成 %E4%B8%AD...，服务端解码后按原值查询
            client.get().uri("/api/projects/by-slug/{slug}", "中文-slug").exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.title").isEqualTo("中文路径作品");
        }

        @Test
        void detailBySlugReturns404ForUnknownSlug() {
            client.get().uri("/api/projects/by-slug/{slug}", "not-exists").exchange()
                    .expectStatus().isNotFound();
        }

        @Test
        void legacyDetailByIdStillWorks() {
            client.get().uri("/api/projects/{id}", personalSiteId).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.slug").isEqualTo("personal-site");

            client.get().uri("/api/projects/{id}", 999_999).exchange()
                    .expectStatus().isNotFound();
        }

        @Test
        void anonymousWriteIsRejectedAndDataUnchanged() {
            client.post().uri("/api/projects")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"slug\":\"hack\"}")
                    .exchange()
                    // 没有 CSRF Token 的匿名写请求会在 CsrfFilter 被拒绝，返回 403
                    .expectStatus().isForbidden();

            client.delete().uri("/api/projects/{id}", personalSiteId).exchange()
                    .expectStatus().isForbidden();

            assertThat(jdbc.sql("SELECT COUNT(*) FROM projects").query(Integer.class).single()).isEqualTo(3);
        }

        @Test
        void nonPublicGetRequiresAuthentication() {
            client.get().uri("/api/admin/projects").exchange()
                    .expectStatus().isUnauthorized();
        }

        private void insert(String slug, String title, boolean star, String stack, String body, String links) {
            jdbc.sql("""
                    INSERT INTO projects (slug, title, summary, stack, body_markdown, links, star_project)
                    VALUES (:slug, :title, :summary, :stack, :body, :links, :star)
                    """)
                    .param("slug", slug)
                    .param("title", title)
                    .param("summary", title + " 摘要")
                    .param("stack", stack)
                    .param("body", body)
                    .param("links", links)
                    .param("star", star)
                    .update();
        }
    }

    @Test
    void sessionCookieIsHttpOnly() {
        client.get().uri("/api/auth/csrf")
                .exchange()
                .expectStatus().isOk()
                .expectCookie().httpOnly("JSESSIONID", true)
                .expectCookie().path("JSESSIONID", "/")
                .expectCookie().sameSite("JSESSIONID", "Lax");
    }

}
