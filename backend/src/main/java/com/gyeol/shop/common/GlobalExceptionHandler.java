package com.gyeol.shop.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.filter.ServerHttpObservationFilter;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> handleApi(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(new ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse handleValidation(MethodArgumentNotValidException e) {
        var error = e.getBindingResult().getFieldError();
        return new ErrorResponse(error == null ? "입력값을 확인해 주세요." : error.getDefaultMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse handleUnreadable(Exception e) {
        return new ErrorResponse("요청 형식이 올바르지 않습니다.");
    }

    /** 같은 데이터를 바꾸는 요청이 겹쳐 DB가 한쪽을 되돌린 경우입니다. 바뀐 것이 없으므로 다시 시도하면 됩니다. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ErrorResponse handleConcurrency(ConcurrencyFailureException e, HttpServletRequest request) {
        // 화면에는 재고 부족과 같은 409로 나가므로, 지표와 추적에서 구분되도록 예외를 남깁니다.
        ServerHttpObservationFilter.findObservationContext(request).ifPresent(context -> context.setError(e));
        return new ErrorResponse("다른 요청과 겹쳤습니다. 다시 시도해 주세요.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.CONTENT_TOO_LARGE)
    ErrorResponse handleTooLarge(MaxUploadSizeExceededException e) {
        return new ErrorResponse("사진은 5MB까지 올릴 수 있습니다.");
    }

    @ExceptionHandler(AuthenticationException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    ErrorResponse handleAuthentication(AuthenticationException e) {
        return new ErrorResponse("이메일 또는 비밀번호가 올바르지 않습니다.");
    }
}
