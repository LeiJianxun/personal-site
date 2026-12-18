package com.leijianxun.personal_site_backend.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class UserRepository {
    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UserAccount> findByUsername(String username) {
        return jdbc.sql("""
            SELECT id, username, password_hash, role, enabled
            FROM users
            WHERE username = :username
            """)
                .param("username", username)
                .query(UserAccount.class)
                .optional();
    }


    public record UserAccount(
            long id,
            String username,
            String passwordHash,
            String role,
            boolean enabled
    ) {}
}
