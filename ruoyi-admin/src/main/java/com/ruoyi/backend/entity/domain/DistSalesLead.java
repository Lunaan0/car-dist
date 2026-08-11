package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.backend.enums.SalesLeadLevel;
import com.ruoyi.backend.enums.SalesLeadSource;
import com.ruoyi.backend.enums.SalesLeadStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 门店意向客户线索。
 *
 * <p>线索归属门店，负责人单独记录。客户只选择门店时负责人可为空，业务员 App 仅能操作
 * 已分配给本人的线索，避免同一门店的业务员相互查看或修改客户跟进内容。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_sales_lead")
public class DistSalesLead extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long storeId;
    /** 线索所属业务类型，当前新车业务使用 new_car。 */
    private String businessType;
    private Long customerUserId;
    private String customerName;
    private String customerPhone;
    private Long desiredCarModelId;
    private String desiredCarModelName;
    private SalesLeadSource source;
    private SalesLeadLevel leadLevel;
    private SalesLeadStatus leadStatus;
    private Long assignedSalesmanId;
    private LocalDateTime assignedAt;
    private LocalDateTime latestFollowedAt;
    /** 最近一次关联订单时间，用于合并线索后的列表排序。 */
    private LocalDateTime latestOrderAt;
    private String invalidReason;
}
