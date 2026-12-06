package io.github.rayalways.campuseventsignup.infrastructure;

import io.github.rayalways.campuseventsignup.identity.User;
import io.github.rayalways.campuseventsignup.identity.UserRepository;
import java.sql.PreparedStatement;
import java.sql.Statement;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserRepository implements UserRepository, io.github.rayalways.campuseventsignup.identity.AccountLookup {
    private final JdbcTemplate jdbc;
    public JdbcUserRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public java.util.Optional<Account> findByUsername(String username) {
        return jdbc.query("SELECT user_id, username, nickname, password_hash FROM users WHERE username=?",
            (row, index) -> new Account(new User(row.getString("user_id"), row.getString("username"), row.getString("nickname")),
                row.getString("password_hash")), username).stream().findFirst();
    }

    @Override
    public User create(String username, String nickname, String passwordHash) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO users (username, nickname, password_hash) VALUES (?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, username);
            statement.setString(2, nickname);
            statement.setString(3, passwordHash);
            return statement;
        }, key);
        return new User(key.getKey().toString(), username, nickname);
    }
}