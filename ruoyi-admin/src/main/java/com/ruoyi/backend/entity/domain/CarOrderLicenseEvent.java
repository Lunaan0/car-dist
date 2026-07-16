package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 不可覆盖的牌证办理事件，用于资料、节点、选号和归档的完整追溯。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_order_license_event")
public class CarOrderLicenseEvent extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long licenseId;
    private String eventType;
    private String fromStatus;
    private String toStatus;
    private String eventContent;
    private String operatorName;
}
