package com.xsframework.starter.web;

import com.xsframework.common.ErrorCode;
import com.xsframework.common.TraceContext;

/** Uniform response envelope; the trace id is filled from the active request context (ADR 0013). */
public record ApiResponse<T>(String code, String message, T data, String traceId) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("0", "OK", data, TraceContext.current());
    }

    public static <T> ApiResponse<T> fail(ErrorCode errorCode, String message) {
        return new ApiResponse<>(errorCode.code(), message, null, TraceContext.current());
    }
}
