package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import com.ruoyi.server.enums.CarCategory;
import com.ruoyi.server.enums.CarStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 车型主数据
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_model")
public class CarModel extends BaseEntity {
    /**
     * 车型ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 车型编码，如 XRS7
     */
    private String code;

    /**
     * 车型名称，如 星润 S7
     */
    private String name;

    /**
     * 车辆图片的本地路径
     */
    private String imagePath;

    /** 车型封面未裁剪原图，仅供管理端重新裁剪；App 只使用 imagePath。 */
    private String originalImagePath;

    /**
     * 详情图对象键，逗号分隔，最多5张；App 车辆详情页轮播展示
     */
    private String detailImages;

    /**
     * 品牌，如 星润
     */
    private String brand;

    /**
     * 车型类别
     */
    private CarCategory category;

    /**
     * 简介
     */
    private String description;

    /**
     * 车的状态，是新车，二手车，还是以租代购
     */
    private CarStatus status;

    /**
     * 是否上架
     */
    private Boolean isActive;

    /**
     * 排序权重
     */
    private Integer sortOrder;
}
