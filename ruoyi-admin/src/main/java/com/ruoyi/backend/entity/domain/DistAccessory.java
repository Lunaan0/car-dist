package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;

import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.common.annotation.Excel;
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

    @Excel(name = "分类", width = 14, targetAttr = "name")
    private CategoryType categoryType;

    @Excel(name = "商品名称", width = 24)
    private String accessoryName;

    private String accessoryImage;

    @Excel(name = "适用车型", width = 20)
    private String applicableModel;

    @Excel(name = "规格说明", width = 30, wrapText = true)
    private String specification;

    @Excel(name = "质保说明", width = 30, wrapText = true)
    private String warrantyDesc;

    @Excel(name = "售价（元）", width = 14, scale = 2)
    private BigDecimal price;

    /** 配件直接成本（元），仅后台写入，下单时复制到订单明细。 */
    @JsonIgnore
    private BigDecimal cost;

    @Excel(name = "市场价（元）", width = 14, scale = 2)
    private BigDecimal marketPrice;

    @Excel(name = "库存", width = 10)
    private Integer stock;

    @Excel(name = "销售单位", width = 12)
    private String unit;

    @Excel(name = "标签", width = 24)
    private String tags;

    @Excel(name = "状态", width = 12, readConverterExp = "0=上架,1=停用")
    private String status;

    @Excel(name = "显示排序", width = 12)
    private Integer sortOrder;
}
