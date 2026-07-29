package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** App 端广告位运行时配置。 */
@Data
public class AppWechatAdSlotVO {

    private String slotCode;
    private String componentType;
    private String unitId;
    private String adType;
    private Integer adIntervals;
    private String minBaseLibrary;
}
