package io.github.rayalways.campuseventsignup.identity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RegistrationService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TransactionTemplate creation;

    public RegistrationService(UserRepository users, PasswordEncoder passwords, PlatformTransactionManager transactions) {
        this.users = users;
        this.passwords = passwords;
        this.creation = new TransactionTemplate(transactions);
        this.creation.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public User register(Map<String, Object> input) {
        String username = trim(text(input.get("username")));
        String nickname = trim(text(input.get("nickname")));
        String password = text(input.get("password"));
        Map<String, String> fields = new LinkedHashMap<>();
        if (username == null || !username.matches("[A-Za-z0-9_]{3,32}")) {
            fields.put("username", "用户名须为3–32位英文字母、数字或下划线");
        }
        if (nickname == null || nickname.isEmpty() || points(nickname) > 32 || !validUnicode(nickname)) {
            fields.put("nickname", "昵称须为1–32个字符");
        }
        if (password == null || trim(password).isEmpty() || points(password) < 8 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72 || !validUnicode(password)) {
            fields.put("password", "密码须至少8个字符、UTF-8不超过72字节，且不能全为空白");
        }
        if (!fields.isEmpty()) {
            throw new ApiFailure(400, "VALIDATION_ERROR", "请检查输入内容", Map.of("fields", fields));
        }
        String normalizedUsername = username.toLowerCase(Locale.ROOT);
        String passwordHash = passwords.encode(password);
        try {
            return creation.execute(status -> users.create(normalizedUsername, nickname, passwordHash));
        } catch (DuplicateKeyException exception) {
            throw new ApiFailure(409, "USERNAME_TAKEN", "该用户名已被使用", Map.of("fields", Map.of("username", "该用户名已被使用")));
        }
    }

    public static String loginUsername(String rawUsername, String password) {
        String username = trim(rawUsername);
        Map<String, String> fields = new LinkedHashMap<>();
        if (username == null || !username.matches("[A-Za-z0-9_]{3,32}"))
            fields.put("username", "用户名须为3–32位英文字母、数字或下划线");
        if (password == null || trim(password).isEmpty() || password.getBytes(StandardCharsets.UTF_8).length > 72 || !validUnicode(password))
            fields.put("password", "密码不能为空白且UTF-8不超过72字节");
        if (!fields.isEmpty()) throw new ApiFailure(400, "VALIDATION_ERROR", "请检查输入内容", Map.of("fields", fields));
        return username.toLowerCase(Locale.ROOT);
    }

    private static String text(Object value) { return value instanceof String string ? string : null; }
    private static int points(String value) { return value.codePointCount(0, value.length()); }
    private static boolean blank(int point) { return Character.isWhitespace(point) || Character.isSpaceChar(point); }
    private static String trim(String value) {
        if (value == null) return null;
        int start = 0, end = value.length();
        while (start < end && blank(value.codePointAt(start))) start += Character.charCount(value.codePointAt(start));
        while (end > start && blank(value.codePointBefore(end))) end -= Character.charCount(value.codePointBefore(end));
        return value.substring(start, end);
    }
    private static boolean validUnicode(String value) {
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (Character.isHighSurrogate(current)) {
                if (++index >= value.length() || !Character.isLowSurrogate(value.charAt(index))) return false;
            } else if (Character.isLowSurrogate(current)) return false;
        }
        return true;
    }
}