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

    /** 保险保障小项主键。 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 保障小项编码，用于业务识别及检索。 */
    private String itemCode;

    /** 保障小项名称，例如交强险、第三者责任险。 */
    private String itemName;

    /** 适用险种类型。 */
    private String insuranceType;

    /** 保障小项分类，用于页面分组展示。 */
    private String itemCategory;

    /** 保障责任及保障范围说明。 */
    private String coverageDescription;

    /** 建议默认保费，单位为分；未设置时按 0 处理。 */
    private Long defaultPremiumCents;

    /** 页面及列表展示排序值，数值越小越靠前。 */
    private Integer sortOrder;

    /** 启用状态，默认使用 enabled。 */
    private String status;
}
