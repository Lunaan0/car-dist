package com.ruoyi.server.entity.vo;

import com.ruoyi.server.enums.SalesLeadLevel;
import com.ruoyi.server.enums.SalesLeadSource;
import com.ruoyi.server.enums.SalesLeadStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Date;

/**
 * 业务员线索列表数据。
 *
 * <p>仅保留线索管理列表和筛选所需字段。负责人、门店、客户内部 ID、订单关联及审计字段
 * 属于服务端数据边界或详情场景，不能在列表接口暴露。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesLeadListVO {
    private Long id;
    private String customerName;
    private String customerPhone;
    private Long desiredCarModelId;
    private String desiredCarModelName;
    private SalesLeadSource source;
    private SalesLeadLevel leadLevel;
    private SalesLeadStatus leadStatus;
    private Date createTime;
    private LocalDateTime latestFollowedAt;
    private String latestFollowContent;
    private String businessType;
    private Integer orderCount;
    private LocalDateTime latestOrderAt;
    /** 最新有效购车订单关联的车型展示数据；无成交订单时为空。 */
    private String vehicleBrand;
    private String vehicleModelName;
    private String vehicleImagePath;
    private LocalDateTime purchaseTime;
}
