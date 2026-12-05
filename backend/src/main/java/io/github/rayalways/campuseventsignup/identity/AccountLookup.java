package io.github.rayalways.campuseventsignup.identity;

import java.util.Optional;

// Separate from the creation-only repository so registration failure fixtures stay functional interfaces.
public interface AccountLookup {
    Optional<Account> findByUsername(String username);
    record Account(User user, String passwordHash) {}
}
