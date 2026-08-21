package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 营销主管申请详情，原始角色字段不直接对外暴露。 */
@Data
public class MarketingManagerApplicationDetailVO extends MarketingManagerApplicationVO {
    private List<MarketingManagerApplicationLogVO> logs;
}
