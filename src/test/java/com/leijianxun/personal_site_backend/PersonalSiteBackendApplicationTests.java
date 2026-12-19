package com.leijianxun.personal_site_backend;

import com.leijianxun.personal_site_backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PersonalSiteBackendApplicationTests {

	@Test
	void contextLoads() {
	}

	@Test
	void testPasswordEncoder(@Autowired PasswordEncoder encoder) {
		String hash = encoder.encode("test123456");

		assertThat(encoder.matches("test123456", hash)).isTrue();
		assertThat(encoder.matches("wrong", hash)).isFalse();

	}

	@Test
	@Transactional
	void testFindByUsername(
			@Autowired UserRepository users,
			@Autowired JdbcClient jdbc) {

		jdbc.sql("""
            INSERT INTO users (username, password_hash, role)
            VALUES ('test_admin', 'mock_hash', 'ADMIN')
            """).update();

		var user = users.findByUsername("test_admin").orElseThrow();

		assertThat(user.username()).isEqualTo("test_admin");
		assertThat(user.passwordHash()).isEqualTo("mock_hash");
		assertThat(user.role()).isEqualTo("ADMIN");
		assertThat(user.enabled()).isTrue();

		assertThat(users.findByUsername("missing_user").isEmpty()).isTrue();
	}

	@Test
	@Transactional
	void testUserDetailsService(
			@Autowired UserDetailsService service,
			@Autowired JdbcClient jdbc) {

		jdbc.sql("""
            INSERT INTO users (username, password_hash, role, enabled)
            VALUES ('test_admin', 'mock_hash', 'ADMIN', TRUE),
                   ('test_user', 'mock_hash', 'USER', FALSE)
            """).update();

		var admin = service.loadUserByUsername("test_admin");

		assertThat(admin.getUsername()).isEqualTo("test_admin");
		assertThat(admin.isEnabled()).isTrue();
		assertThat(admin.getAuthorities().iterator().next()
				.getAuthority()).isEqualTo("ROLE_ADMIN");

		var user = service.loadUserByUsername("test_user");
		assertThat(user.isEnabled()).isFalse();

		assertThrows(UsernameNotFoundException.class,
				() -> service.loadUserByUsername("missing_user"));
	}

	@Test
	@Transactional
	void testAdminLogin(
			@Autowired MockMvc mvc,
			@Autowired JdbcClient jdbc,
			@Autowired PasswordEncoder encoder) throws Exception {

		String password = UUID.randomUUID().toString();

		jdbc.sql("""
            INSERT INTO users (username, password_hash, role)
            VALUES ('test_admin', :hash, 'ADMIN')
            """)
				.param("hash", encoder.encode(password))
				.update();

		var result = mvc.perform(formLogin("/api/auth/login")
						.user("test_admin")
						.password(password))
				.andExpect(status().isNoContent())
				.andExpect(authenticated().withUsername("test_admin"))
				.andReturn();

		var session = (MockHttpSession) result.getRequest().getSession(false);

		assertThat(session).isNotNull();

		mvc.perform(get("/api/projects/star").session(session))
				.andExpect(status().isOk())
				.andExpect(authenticated().withUsername("test_admin"));

		mvc.perform(post("/api/auth/logout").session(session))
				.andExpect(status().isForbidden());

		mvc.perform(post("/api/auth/logout")
						.session(session)
						.with(csrf().useInvalidToken()))
				.andExpect(status().isForbidden());

		mvc.perform(get("/api/admin/me").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("test_admin"));

		mvc.perform(post("/api/auth/logout")
						.session(session)
						.with(csrf()))
				.andExpect(status().isNoContent())
				.andExpect(unauthenticated());

		assertThat(session.isInvalid()).isTrue();

		mvc.perform(get("/api/admin/me")
						.session(session)
						.accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isUnauthorized())
				.andExpect(unauthenticated());
	}

	@Test
	@Transactional
	void testWrongPassword(
			@Autowired MockMvc mvc,
			@Autowired JdbcClient jdbc,
			@Autowired PasswordEncoder encoder) throws Exception {

		String password = UUID.randomUUID().toString();

		jdbc.sql("""
            INSERT INTO users (username, password_hash, role)
            VALUES ('test_admin', :hash, 'ADMIN')
            """)
				.param("hash", encoder.encode(password))
				.update();

		mvc.perform(formLogin("/api/auth/login")
						.user("test_admin")
						.password(password + "-wrong"))
				.andExpect(status().isUnauthorized())
				.andExpect(unauthenticated());
	}

	@Test
	@WithMockUser(roles = "USER")
	void testUserCannotAccessAdmin(@Autowired MockMvc mvc) throws Exception {
		mvc.perform(get("/api/admin/me"))
				.andExpect(status().isForbidden());
	}

	@Test
	void testAnonymousCannotAccessAdmin(@Autowired MockMvc mvc)
			throws Exception {
		mvc.perform(get("/api/admin/me")
						.accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isUnauthorized())
				.andExpect(header().doesNotExist("WWW-Authenticate"))
				.andExpect(unauthenticated());
	}

	@Test
	void testAnonymousProjectPostWithCsrf(@Autowired MockMvc mvc)
			throws Exception {
		mvc.perform(post("/api/projects")
						.with(csrf())
						.accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isUnauthorized())
				.andExpect(unauthenticated());
	}

	@Test
	void testAnonymousCanGetCsrfToken(@Autowired MockMvc mvc)
			throws Exception {
		mvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.csrfToken").isNotEmpty())
				.andExpect(unauthenticated());
	}

	@Test
	void testLoginRequiresValidCsrf(@Autowired MockMvc mvc)
			throws Exception {
		mvc.perform(post("/api/auth/login"))
				.andExpect(status().isForbidden())
				.andExpect(unauthenticated());

		mvc.perform(post("/api/auth/login")
						.with(csrf().useInvalidToken()))
				.andExpect(status().isForbidden())
				.andExpect(unauthenticated());
	}

}
