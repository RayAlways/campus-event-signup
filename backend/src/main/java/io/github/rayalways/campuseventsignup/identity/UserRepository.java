package io.github.rayalways.campuseventsignup.identity;

public interface UserRepository {
    User create(String username, String nickname, String passwordHash);
}