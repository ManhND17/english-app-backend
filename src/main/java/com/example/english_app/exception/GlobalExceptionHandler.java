package com.example.english_app.exception;

import com.example.english_app.dto.response.ErrorResponse;
import com.example.english_app.dto.response.limit.RetryDetails;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;

/**
 * Every error body is built by {@link #error}: status and code always come from one {@link ErrorCode}, so a code
 * means the same thing wherever it is returned. Errors raised in the security filters go through
 * {@link ApiErrorWriter} with the same body.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ErrorResponse> handleAppException(
            AppException ex,
            HttpServletRequest request) {

        ErrorCode errorCode = ex.getErrorCode();

        // Ưu tiên custom message (nếu có) hơn message mặc định của ErrorCode.
        // Custom message được set khi dùng new AppException(errorCode, "chi tiết lỗi cụ thể").
        String message = (ex.getMessage() != null && !ex.getMessage().equals(errorCode.getMessage()))
                ? ex.getMessage()
                : errorCode.getMessage();

        // Log warn cho các lỗi server-side để dễ debug trên Azure App Service logs
        if (errorCode.getHttpStatus().is5xxServerError()) {
            log.warn("AppException [{}] on {}: {}", errorCode.getCode(), request.getRequestURI(), message);
        }

        ResponseEntity<ErrorResponse> response = error(errorCode, message, request, ex.getData());
        if (ex.getData() instanceof RetryDetails retry) {
            return ResponseEntity.status(response.getStatusCode())
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(retry.retryAfterSeconds()))
                    .body(response.getBody());
        }
        return response;
    }

    /**
     * Bắt lỗi khi client thiếu @RequestParam bắt buộc (vd: thiếu sessionId, questionId, word).
     * Trả 400 Bad Request thay vì để fallback sang 500 Internal Server Error.
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex,
            HttpServletRequest request) {

        String message = String.format("Thiếu tham số bắt buộc: '%s' (kiểu: %s)",
                ex.getParameterName(), ex.getParameterType());
        log.warn("Missing required request parameter on {}: {}", request.getRequestURI(), message);
        return error(ErrorCode.MISSING_PARAMETER, message, request);
    }

    /** Multipart request without a required @RequestPart (e.g. the uploaded file). */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(
            MissingServletRequestPartException ex,
            HttpServletRequest request) {

        return error(ErrorCode.MISSING_REQUEST_PART,
                String.format("Thiếu phần dữ liệu bắt buộc: '%s'", ex.getRequestPartName()), request);
    }

    /**
     * Bắt lỗi khi client gửi sai kiểu dữ liệu cho param (vd: sessionId="abc" thay vì Long).
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {

        String message = String.format("Tham số '%s' không đúng định dạng. Giá trị nhận được: '%s'",
                ex.getName(), ex.getValue());
        log.warn("Type mismatch on {}: {}", request.getRequestURI(), message);
        return error(ErrorCode.PARAMETER_TYPE_MISMATCH, message, request);
    }

    /**
     * Bắt lỗi khi file audio vượt quá giới hạn kích thước được cấu hình (spring.servlet.multipart.max-file-size).
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSize(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request) {

        return error(ErrorCode.FILE_TOO_LARGE, null, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request) {

        return error(ErrorCode.METHOD_NOT_ALLOWED,
                String.format("Phương thức %s không được hỗ trợ cho đường dẫn này", ex.getMethod()), request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request) {

        return error(ErrorCode.UNSUPPORTED_MEDIA_TYPE, null, request);
    }

    /** @Valid on a request body (MethodArgumentNotValidException) or on a @ModelAttribute (BindException). */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            BindException ex,
            HttpServletRequest request) {

        String message = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error -> error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return error(ErrorCode.VALIDATION_FAILED, message, request);
    }

    /** Constraints on @RequestParam / @PathVariable of @Validated controllers. */
    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
            jakarta.validation.ConstraintViolationException ex,
            HttpServletRequest request) {

        String message = ex.getConstraintViolations()
                .stream()
                .map(jakarta.validation.ConstraintViolation::getMessage)
                .sorted()
                .collect(Collectors.joining(", "));
        return error(ErrorCode.VALIDATION_FAILED, message, request);
    }

    /** Constraints on handler parameters validated by Spring MVC itself (controllers without @Validated). */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(
            HandlerMethodValidationException ex,
            HttpServletRequest request) {

        String message = ex.getAllErrors()
                .stream()
                .map(error -> error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining(", "));
        return error(ErrorCode.VALIDATION_FAILED, message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableMessage(
            HttpMessageNotReadableException ex,
            HttpServletRequest request) {

        return error(ErrorCode.INVALID_REQUEST, "Invalid JSON request body or numeric value", request);
    }

    /**
     * A unique / foreign-key constraint the service did not check first (e.g. two requests creating the same row at
     * once): the client's data conflicts, it is not a server failure.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
            DataIntegrityViolationException ex,
            HttpServletRequest request) {

        log.warn("Data integrity violation on {}: {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return error(ErrorCode.DATA_CONFLICT, null, request);
    }

    /** Someone else saved the same row (@Version) between our read and our write. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(
            OptimisticLockingFailureException ex,
            HttpServletRequest request) {

        return error(ErrorCode.CONCURRENT_UPDATE, null, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest request) {

        return error(ErrorCode.ACCESS_DENIED, null, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(
            Exception ex,
            HttpServletRequest request) {

        // Log the exception to the console so we can debug it on Azure
        log.error("Unhandled exception occurred: ", ex);
        return error(ErrorCode.SYSTEM_ERROR, null, request);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<Void> handleNoResourceFoundException(
            org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        // Trả về 404 trống để tránh lỗi HttpMediaTypeNotAcceptableException
        // khi trình duyệt tự động tìm kiếm favicon.ico hoặc robots.txt
        return ResponseEntity.notFound().build();
    }

    private static ResponseEntity<ErrorResponse> error(ErrorCode errorCode, String message, HttpServletRequest request) {
        return error(errorCode, message, request, null);
    }

    private static ResponseEntity<ErrorResponse> error(
            ErrorCode errorCode, String message, HttpServletRequest request, Object data) {
        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ErrorResponse.of(errorCode, message, request.getRequestURI(), data));
    }
}
