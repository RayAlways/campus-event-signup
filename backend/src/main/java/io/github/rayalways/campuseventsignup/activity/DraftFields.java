package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

public record DraftFields(String title, String description, String location, Integer capacity,
        String enrollmentMode, String exitPolicy, Instant registrationOpensAt,
        Instant registrationClosesAt, Instant startsAt, Instant endsAt) {
    public static final List<String> NAMES = List.of("title", "description", "location", "capacity",
        "enrollmentMode", "exitPolicy", "registrationOpensAt", "registrationClosesAt", "startsAt", "endsAt");

    public static DraftFields parse(Map<String, Object> input, boolean editing) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (String name : input.keySet())
            if (!NAMES.contains(name) && !(editing && name.equals("expectedConfigVersion")))
                errors.put(name, "此字段不可写");
        if (editing) for (String name : NAMES)
            if (!input.containsKey(name)) errors.put(name, "请提交完整编辑内容，未设置字段传null");
        String title = text(input, "title", 100, true, errors);
        String description = text(input, "description", 5000, false, errors);
        String location = text(input, "location", 200, true, errors);
        Integer capacity = input.get("capacity") == null ? null : capacity(input.get("capacity"), errors);
        String mode = choice(input, "enrollmentMode", Set.of("FIRST_COME_FIRST_SERVED", "APPROVAL_REQUIRED"), errors);
        String policy = choice(input, "exitPolicy", Set.of("FREE", "APPROVAL_REQUIRED"), errors);
        Instant opens = time(input, "registrationOpensAt", errors), closes = time(input, "registrationClosesAt", errors);
        Instant starts = time(input, "startsAt", errors), ends = time(input, "endsAt", errors);
        if (opens != null && closes != null && !opens.isBefore(closes)) errors.put("registrationClosesAt", "报名截止须晚于报名开始");
        if (closes != null && starts != null && closes.isAfter(starts)) errors.put("startsAt", "活动开始不得早于报名截止");
        if (starts != null && ends != null && !starts.isBefore(ends)) errors.put("endsAt", "活动结束须晚于活动开始");
        if (!errors.isEmpty()) throw invalid(errors);
        return new DraftFields(title, description, location, capacity, mode, policy, opens, closes, starts, ends);
    }
    public Map<String, Object> values() {
        Map<String, Object> result = new TreeMap<>();
        Object[] values = {title, description, location, capacity, enrollmentMode, exitPolicy,
            registrationOpensAt, registrationClosesAt, startsAt, endsAt};
        for (int i = 0; i < NAMES.size(); i++)
            result.put(NAMES.get(i), values[i] instanceof Instant time ? time.toString() : values[i]);
        return result;
    }
    static Integer capacity(Object amount, Map<String,String> errors) {
        if (amount instanceof Number && amount.toString().matches("[1-9][0-9]*")) {
            try { return Integer.valueOf(amount.toString()); } catch (NumberFormatException ignored) { }
        }
        errors.put("capacity", "容量须为1至2147483647的整数");
        return null;
    }

    static String trim(String text) {
        int start = 0, end = text.length();
        while (start < end && blank(text.codePointAt(start))) start += Character.charCount(text.codePointAt(start));
        while (end > start && blank(text.codePointBefore(end))) end -= Character.charCount(text.codePointBefore(end));
        return text.substring(start, end);
    }
    private static boolean blank(int point) { return Character.isWhitespace(point) || Character.isSpaceChar(point); }
    static String text(Map<String,Object> input, String name, int limit, boolean strip, Map<String,String> errors) {
        Object raw = input.get(name);
        if (raw == null) return null;
        if (!(raw instanceof String value)) { errors.put(name, "请填写文本"); return null; }
        if (trim(value).isEmpty()) return null;
        if (strip) value = trim(value);
        if (value.codePointCount(0, value.length()) > limit || value.codePoints().anyMatch(c -> c >= 0xD800 && c <= 0xDFFF))
            errors.put(name, "内容须为有效文本，至多" + limit + "个字符");
        return value;
    }
    private static String choice(Map<String,Object> input, String name, Set<String> choices, Map<String,String> errors) {
        Object raw = input.get(name);
        if (raw == null) return null;
        if (raw instanceof String value && choices.contains(value)) return value;
        errors.put(name, "请选择有效选项，未设置时传null"); return null;
    }
    static Instant time(Map<String,Object> input, String name, Map<String,String> errors) {
        Object raw = input.get(name);
        if (raw == null) return null;
        try {
            Instant value = OffsetDateTime.parse((String)raw).toInstant().truncatedTo(ChronoUnit.MICROS);
            int year = value.atOffset(ZoneOffset.UTC).getYear();
            if (year < 1000 || year > 9999) throw new IllegalArgumentException();
            return value;
        } catch (RuntimeException error) { errors.put(name, "请填写带时区的有效时间（年份1000至9999）"); return null; }
    }
    public static ApiFailure invalid(Map<String,String> fields) {
        return new ApiFailure(400, "VALIDATION_ERROR", "请检查草稿内容", Map.of("fields", fields));
    }
    public static String positiveId(Object input, String name) {
        if (input instanceof String value && value.matches("[1-9][0-9]{0,18}")) {
            try { Long.parseLong(value); return value; } catch (NumberFormatException ignored) { }
        }
        throw invalid(Map.of(name, "须为有效的十进制字符串"));
    }
}
