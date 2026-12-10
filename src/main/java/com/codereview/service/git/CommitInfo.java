package com.codereview.service.git;

/**
 * 命中的提交信息。
 */
public class CommitInfo {

    /** 提交 SHA */
    private String sha;

    /** 提交说明 */
    private String message;

    /** 作者 */
    private String author;

    /**
     * 读取提交 SHA。
     *
     * @return 提交 SHA
     */
    public String getSha() {
        return sha;
    }

    /**
     * 写入提交 SHA。
     *
     * @param sha 提交 SHA
     */
    public void setSha(String sha) {
        this.sha = sha;
    }

    /**
     * 读取提交说明。
     *
     * @return 提交说明
     */
    public String getMessage() {
        return message;
    }

    /**
     * 写入提交说明。
     *
     * @param message 提交说明
     */
    public void setMessage(String message) {
        this.message = message;
    }

    /**
     * 读取作者。
     *
     * @return 作者
     */
    public String getAuthor() {
        return author;
    }

    /**
     * 写入作者。
     *
     * @param author 作者
     */
    public void setAuthor(String author) {
        this.author = author;
    }
}
