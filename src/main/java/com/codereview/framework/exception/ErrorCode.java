package com.codereview.framework.exception;

import lombok.Getter;

/**
 * 错误码枚举。集中在框架层定义，业务不要散落魔法数字。
 */
@Getter
public enum ErrorCode {

    /** 成功 */
    SUCCESS(0, "ok"),

    /** 参数不合法 */
    BAD_REQUEST(400, "请求参数不合法"),

    /** 未登录或登录态失效 */
    UNAUTHORIZED(401, "未登录或登录态已失效"),

    /** 无权限 */
    FORBIDDEN(403, "无权限访问"),

    /** 资源不存在 */
    NOT_FOUND(404, "资源不存在"),

    /** 系统内部错误 */
    INTERNAL_ERROR(500, "系统繁忙，请稍后重试"),

    /** 业务通用错误 */
    BIZ_ERROR(1001, "业务处理失败"),

    /** 用户名或密码错误 */
    LOGIN_FAILED(1002, "用户名或密码错误"),

    /** 账号已禁用 */
    ACCOUNT_DISABLED(1003, "账号已禁用"),

    /** 任务已存在进行中的审查 */
    TASK_ALREADY_RUNNING(1004, "已有进行中的审查任务"),

    /** 仓库拉取或校验失败 */
    REPO_ACCESS_FAILED(1005, "仓库访问失败"),

    /** 当前用户未配置 Git 凭证 */
    GIT_CREDENTIAL_MISSING(1006, "请先配置当前用户的 Git 凭证");

    /** 错误码 */
    private final int code;

    /** 错误信息 */
    private final String msg;

    /**
     * 构造错误码。
     *
     * @param code 错误码数值
     * @param msg  错误信息
     */
    ErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}
