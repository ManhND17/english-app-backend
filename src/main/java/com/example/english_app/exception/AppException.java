package com.example.english_app.exception;

public class AppException extends RuntimeException {
    private final ErrorCode errorCode;
    /** Optional details returned in the error body, e.g. the words still missing from an assignment. */
    private final Object data;

    public AppException(ErrorCode errorCode) {
        this(errorCode, (Object) null);
    }

    public AppException(ErrorCode errorCode, Object data) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
        this.data = data;
    }

    /**
     * Constructor với message tuỳ chỉnh.
     * Dùng khi cần trả thông báo lỗi chi tiết hơn mặc định của ErrorCode.
     */
    public AppException(ErrorCode errorCode, String customMessage) {
        super(customMessage);
        this.errorCode = errorCode;
        this.data = null;
    }

    /** Detailed message plus details for the client, e.g. "Còn 3 lần thử" with {remainingAttempts: 3}. */
    public AppException(ErrorCode errorCode, String customMessage, Object data) {
        super(customMessage);
        this.errorCode = errorCode;
        this.data = data;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Object getData() {
        return data;
    }
}
