package com.ruoyi.server.entity.vo;

import lombok.Builder;
import lombok.Data;

/** App 调起企宗微信小程序所需的最小参数。path 由每次签署请求动态生成。 */
@Data
@Builder
public class ElectronicContractMiniProgramVO {
    private String appId;
    private String originalId;
    private String path;
    /** 微信小程序正式版类型：0。 */
    private Integer type;
}
