package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.io.Serializable;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 车型配置版本
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_variant")
public class CarVariant extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 关联车型
     */
    private Long modelId;

    /**
     * 配置名称，如 智驾Pro版
     */
    private String name;

    /**
     * 官方售价（单位：分）
     */
    private Long priceCents;

    /**
     * 续航（km）
     */
    private Integer rangeKm;

    /**
     * 座位数
     */
    private Integer seats;

    /**
     * 驱动类型，如 后驱/四驱
     */
    private String driveType;

    /**
     * 特性列表，如 ["L2智驾", "8155芯片"]
     */
    private String features;

    /**
     * 是否默认展示
     */
    private Boolean isDefault;
}
