package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_accessory")
public class DistAccessory extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private CategoryType categoryType;

    private String accessoryName;

    private String accessoryImage;

    private String applicableModel;

    private String specification;

    private String warrantyDesc;

    private BigDecimal price;

    private BigDecimal marketPrice;

    private Integer stock;

    private String unit;

    private String tags;

    private String status;

    private Integer sortOrder;
}
