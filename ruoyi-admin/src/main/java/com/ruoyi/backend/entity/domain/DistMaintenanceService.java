package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 上门维保服务项
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_maintenance_service")
public class DistMaintenanceService extends BaseEntity {
    /**
     * 服务ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 服务名称
     */
    private String serviceName;

    /**
     * 服务内容描述
     */
    private String serviceDesc;

    /**
     * 服务类型。使用 {@code MaintenanceServiceType} 固定编码，与 App 技师端维保技能展示保持一致。
     */
    private String serviceType;

    /** 服务所需技能编码，逗号分隔；未配置时不对技师开放抢单，避免按名称猜测资质。 */
    private String requiredSkillCodes;

    /**
     * 价格
     */
    private BigDecimal price;

    /** 维保服务直接成本（元），仅允许后台写入。 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private BigDecimal cost;

    /**
     * 预计时长（分钟）
     */
    private Integer estimatedDuration;

    /**
     * 排序
     */
    private Integer sortOrder;

    /**
     * 0启用 1停用
     */
    private String status;

    private String delFlag;


}
