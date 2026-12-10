package com.codereview.framework.exception;

import lombok.Getter;

/**
 * 业务异常。Service 里判断到业务不满足时抛出，由全局处理器转成 ApiResult。
 */
@Getter
public class BizException extends RuntimeException {

    /** 错误码 */
    private final int code;

    /**
     * 用错误码构造业务异常。
     *
     * @param errorCode 错误码枚举
     */
    public BizException(ErrorCode errorCode) {
        super(errorCode.getMsg());
        this.code = errorCode.getCode();
    }

    /**
     * 用错误码和自定义信息构造业务异常。
     *
     * @param errorCode 错误码枚举
     * @param message   自定义错误信息
     */
    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }
}
