package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.CategoryType;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/** 后台配件目录视图。 */
@Data
public class DistAccessoryManageVO {
    private Long id;
    private CategoryType categoryType;
    private String accessoryName;
    private String accessoryImage;
    private String applicableModel;
    private String specification;
    private String warrantyDesc;
    private BigDecimal price;
    /** 后台可维护的采购成本，用户端 VO 不包含该字段。 */
    private BigDecimal cost;
    private BigDecimal marketPrice;
    private Integer stock;
    private String unit;
    private String tags;
    private String status;
    private Integer sortOrder;
    private String remark;
    private Date createTime;
}
