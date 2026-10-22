package com.ruoyi.server.entity.domain;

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
 * 救援服务类型
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_rescue_service")
public class DistRescueService extends BaseEntity {

    /**
     * 服务ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 服务名称（拖车/搭电/换胎/送燃油）
     */
    private String serviceName;

    /**
     * 图标URL
     */
    private String icon;

    /** 上传图标的公开对象键；内置图标继续使用 icon 字段中的文件名。 */
    private String iconObjectKey;

    /**
     * 起步价
     */
    private BigDecimal startPrice;

    /** 救援起步直接成本（元）。 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private BigDecimal startCost;
    /** 救援每公里直接成本（元）。 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private BigDecimal unitCost;

    /**
     * 单价/公里价
     */
    private BigDecimal unitPrice;

    /**
     * 服务说明
     */
    private String serviceDesc;

    /** 服务所需技能编码，逗号分隔；未配置时不对技师开放抢单，避免按名称猜测资质。 */
    private String requiredSkillCodes;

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
