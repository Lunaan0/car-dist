package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

@Data
public class ChargingAllStatsVo {
    private Integer cityCount;      // 覆盖城市
    private Integer pileCount;      // 充电桩总数
    private Boolean is24Hour;       // 是否全天服务
    private String cityCountText;   // "3,000+"
    private String pileCountText;   // "50万+"
}