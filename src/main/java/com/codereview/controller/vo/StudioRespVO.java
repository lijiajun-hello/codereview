package com.codereview.controller.vo;

import lombok.Data;

/**
 * AgentScope Studio 接入信息，给管理端嵌运行画面用。
 */
@Data
public class StudioRespVO {

    /** 是否开启 Studio 接入 */
    private Boolean enabled;

    /** 后端是否已连上 Studio */
    private Boolean connected;

    /** Studio 地址 */
    private String url;

    /** Studio 项目名 */
    private String project;

    /** 本次运行名 */
    private String runName;
}
