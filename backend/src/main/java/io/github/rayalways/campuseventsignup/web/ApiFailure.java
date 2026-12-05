package io.github.rayalways.campuseventsignup.web;

import java.util.Map;

public class ApiFailure extends RuntimeException {
    public final int status;
    public final String code;
    public final Map<String, ?> details;
    public ApiFailure(int status, String code, String message, Map<String, ?> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }
}