package com.sirius.sirius.util;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;

@Component
@RequiredArgsConstructor
public class PostgresAdvisoryLock {
    private final JdbcTemplate jdbcTemplate;

    public void lock(String key) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "select pg_advisory_xact_lock(hashtext(?))")) {
                statement.setString(1, key);
                statement.execute();
            }
            return null;
        });
    }
}
