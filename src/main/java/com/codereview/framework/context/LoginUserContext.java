package com.codereview.framework.context;

/**
 * 当前登录用户上下文。用 ThreadLocal 保存用户信息，供查询、Agent 会话隔离和审计字段填充使用。
 * 管理员标记给 MyBatis 创建人拦截器判断要不要加 creator_id。
 *
 * 在 HTTP 请求和 MQ 消费线程中都要正确写入和清理，避免串号。
 */
public final class LoginUserContext {

    /** 用户 id 的 ThreadLocal */
    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();

    /** 登录名的 ThreadLocal */
    private static final ThreadLocal<String> USERNAME = new ThreadLocal<>();

    /** 显示名的 ThreadLocal */
    private static final ThreadLocal<String> NICKNAME = new ThreadLocal<>();

    /** 是否管理员的 ThreadLocal */
    private static final ThreadLocal<Boolean> ADMIN = new ThreadLocal<>();

    /**
     * 私有构造，禁止实例化。
     */
    private LoginUserContext() {
    }

    /**
     * 写入当前用户信息。默认不是管理员。
     *
     * @param userId   用户 id
     * @param username 登录名
     * @param nickname 显示名，可为空
     */
    public static void set(Long userId, String username, String nickname) {
        set(userId, username, nickname, false);
    }

    /**
     * 写入当前用户信息和管理员标记。
     *
     * @param userId   用户 id
     * @param username 登录名
     * @param nickname 显示名，可为空
     * @param admin    是否管理员，管理员查询不加创建人条件
     */
    public static void set(Long userId, String username, String nickname, boolean admin) {
        USER_ID.set(userId);
        USERNAME.set(username);
        NICKNAME.set(nickname);
        ADMIN.set(admin);
    }

    /**
     * 读取当前用户 id。
     *
     * @return 用户 id，未写入时为 null
     */
    public static Long getUserId() {
        return USER_ID.get();
    }

    /**
     * 读取当前登录名。
     *
     * @return 登录名，未写入时为 null
     */
    public static String getUsername() {
        return USERNAME.get();
    }

    /**
     * 读取用于展示的姓名：优先显示名，为空时回退到登录名。
     *
     * @return 姓名，未写入任何信息时为 null
     */
    public static String getDisplayName() {
        String nickname = NICKNAME.get();
        if (nickname != null && !nickname.isBlank()) {
            return nickname;
        }
        return USERNAME.get();
    }

    /**
     * 当前登录用户是不是管理员。管理员查库不加创建人条件。
     *
     * @return 是管理员返回 true
     */
    public static boolean isAdmin() {
        return Boolean.TRUE.equals(ADMIN.get());
    }

    /**
     * 当前用户能不能访问这条由 creatorId 创建的数据。管理员可以看全部。
     *
     * @param creatorId 数据创建人 id
     * @return 可以访问返回 true
     */
    public static boolean canAccess(Long creatorId) {
        if (isAdmin()) {
            return true;
        }
        Long userId = USER_ID.get();
        return userId != null && userId.equals(creatorId);
    }

    /**
     * 清理上下文。在 finally 里调用。
     */
    public static void clear() {
        USER_ID.remove();
        USERNAME.remove();
        NICKNAME.remove();
        ADMIN.remove();
    }
}
