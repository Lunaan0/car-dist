package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/**
 * 配置版本 VO (车型详情页展示的配置列表项)
 *
 * @author Liuwl
 * @since 2026/6/30
 */
@Data
public class CarVariantVo {

    /** 配置版本ID */
    private Long id;

    /** 配置名称，如 智驾Pro版 */
    private String name;

    /** 官方售价（单位：分） */
    private Long priceCents;

    /** 续航（km） */
    private Integer rangeKm;

    /** 座位数 */
    private Integer seats;

    /** 驱动类型，如 后驱/四驱 */
    private String driveType;

    /** 特性列表，如 ["L2智驾", "8155芯片"] */
    private List<String> features;

    /** 是否默认展示 */
    private Boolean isDefault;

}
