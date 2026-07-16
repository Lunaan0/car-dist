package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 保险保障项目主数据，例如交强险、第三者责任险和车损险。
 *
 * <p>该表只维护可复用的保障项目定义，不保存单个产品的保额或免赔额。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_insurance_coverage_item")
public class CarInsuranceCoverageItem extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String itemCode;

    private String itemName;

    private String insuranceType;

    private String itemCategory;

    private String coverageDescription;

    private Integer sortOrder;

    private String status;
}
