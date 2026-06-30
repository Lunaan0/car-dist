package com.ruoyi.backend.entity.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.core.domain.BaseEntity;

@TableName("car_brand")
@Data
public class CarBrand extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    @Excel(name = "品牌ID", cellType = com.ruoyi.common.annotation.Excel.ColumnType.NUMERIC)
    private Long id;

    @Excel(name = "品牌名称")
    private String brandName;

    @Excel(name = "品牌logo")
    private String brandLogo;

    @Excel(name = "状态", readConverterExp = "0=停用,1=正常")
    private Integer status;

    private String remark;
}