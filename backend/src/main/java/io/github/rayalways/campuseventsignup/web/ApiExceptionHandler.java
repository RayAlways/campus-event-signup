package io.github.rayalways.campuseventsignup.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(ApiFailure.class)
    ResponseEntity<?> business(ApiFailure error, HttpServletRequest request) {
        return response(error.status, error.code, error.getMessage(), error.details, request);
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class})
    ResponseEntity<?> malformed(Exception error, HttpServletRequest request) {
        return response(400, "VALIDATION_ERROR", "请求内容格式不正确", Map.of("fields", Map.of("request", "请提交有效的JSON对象")), request);
    }
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<?> missing(Exception error, HttpServletRequest request) {
        return response(404, "NOT_FOUND", "未找到请求的资源", Map.of(), request);
    }
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<?> method(HttpRequestMethodNotSupportedException error, HttpServletRequest request) {
        return ResponseEntity.status(405).headers(error.getHeaders()).header("Cache-Control", "no-store")
            .body(Responses.error("METHOD_NOT_ALLOWED", "请求方法不支持", Map.of(), request));
    }
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> database(Exception error, HttpServletRequest request) {
        // Do not log exception messages, SQL parameters, submitted values or hashes.
        log.warn("Database operation failed; requestId={}", request.getAttribute("requestId"));
        return response(503, "RETRYABLE_FAILURE", "服务暂时不可用，请稍后重试", Map.of(), request);
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<?> unexpected(Exception error, HttpServletRequest request) {
        log.error("Request failed; requestId={}", request.getAttribute("requestId"));
        return response(500, "INTERNAL_ERROR", "服务暂时不可用，请稍后重试", Map.of(), request);
    }
    private ResponseEntity<?> response(int status, String code, String message, Map<String, ?> details, HttpServletRequest request) {
        return ResponseEntity.status(status).header("Cache-Control", "no-store")
            .body(Responses.error(code, message, details, request));
    }
}