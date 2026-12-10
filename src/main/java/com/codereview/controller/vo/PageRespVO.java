package com.codereview.controller.vo;

import lombok.Data;

import java.util.List;

/**
 * 分页响应。
 *
 * @param <T> 列表元素类型
 */
@Data
public class PageRespVO<T> {

    /** 总条数 */
    private long total;

    /** 数据列表 */
    private List<T> list;
}
