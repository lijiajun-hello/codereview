package com.codereview.framework.exception;

import com.codereview.framework.web.ApiResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理。把业务异常和参数校验异常统一转成 ApiResult。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理业务异常。
     *
     * @param e 业务异常
     * @return 失败结果
     */
    @ExceptionHandler(BizException.class)
    public ApiResult<Void> handleBizException(BizException e) {
        log.warn("business exception, code={}, msg={}", e.getCode(), e.getMessage());
        return ApiResult.error(e.getCode(), e.getMessage());
    }

    /**
     * 处理请求体参数校验异常。
     *
     * @param e 校验异常
     * @return 失败结果，带上第一个字段的错误信息
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResult<Void> handleValidationException(MethodArgumentNotValidException e) {
        String msg = firstFieldError(e.getBindingResult().getFieldErrors());
        log.warn("request validation failed, msg={}", msg);
        return ApiResult.error(ErrorCode.BAD_REQUEST.getCode(), msg);
    }

    /**
     * 处理表单绑定校验异常。
     *
     * @param e 绑定异常
     * @return 失败结果
     */
    @ExceptionHandler(BindException.class)
    public ApiResult<Void> handleBindException(BindException e) {
        String msg = firstFieldError(e.getBindingResult().getFieldErrors());
        log.warn("bind validation failed, msg={}", msg);
        return ApiResult.error(ErrorCode.BAD_REQUEST.getCode(), msg);
    }

    /**
     * 静态资源不存在时保持 404，不要被兜底处理器转成 JSON 500。
     *
     * @param e 资源不存在
     * @return 404
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Void> handleNoResource(NoResourceFoundException e) {
        return ResponseEntity.notFound().build();
    }

    /**
     * 兜底处理未捕获异常。日志打堆栈，对外不暴露内部细节。
     *
     * @param e 异常
     * @return 失败结果
     */
    @ExceptionHandler(Exception.class)
    public ApiResult<Void> handleException(Exception e) {
        log.error("unexpected error", e);
        return ApiResult.error(ErrorCode.INTERNAL_ERROR.getCode(), ErrorCode.INTERNAL_ERROR.getMsg());
    }

    /**
     * 取第一个字段校验错误的提示，没有则回退到通用提示。
     *
     * @param errors 字段错误列表
     * @return 错误信息
     */
    private String firstFieldError(java.util.List<FieldError> errors) {
        if (errors == null || errors.isEmpty()) {
            return ErrorCode.BAD_REQUEST.getMsg();
        }
        return errors.get(0).getDefaultMessage();
    }
}
