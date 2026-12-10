package com.codereview.framework.web;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一响应结构。成功码固定为 0。
 *
 * @param <T> 数据类型
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResult<T> {

    /** 成功码 */
    private static final int SUCCESS_CODE = 0;

    /** 默认成功提示 */
    private static final String SUCCESS_MSG = "ok";

    /** 状态码，0 表示成功 */
    private int code;

    /** 提示信息 */
    private String msg;

    /** 业务数据 */
    private T data;

    /**
     * 构造成功响应。
     *
     * @param data 业务数据
     * @return 成功结果
     */
    public static <T> ApiResult<T> success(T data) {
        return new ApiResult<>(SUCCESS_CODE, SUCCESS_MSG, data);
    }

    /**
     * 构造无数据的成功响应。
     *
     * @return 成功结果
     */
    public static <T> ApiResult<T> success() {
        return success(null);
    }

    /**
     * 构造失败响应。
     *
     * @param code 错误码
     * @param msg  错误信息
     * @return 失败结果
     */
    public static <T> ApiResult<T> error(int code, String msg) {
        return new ApiResult<>(code, msg, null);
    }
}
