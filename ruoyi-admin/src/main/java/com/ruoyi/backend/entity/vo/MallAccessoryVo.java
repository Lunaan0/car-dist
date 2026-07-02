package com.ruoyi.backend.entity.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class MallAccessoryVo {

    private Long id;

    private Integer categoryType;

    private String categoryTypeName;

    private String accessoryName;

    private String accessoryImage;

    private String applicableModel;

    private BigDecimal price;

    private BigDecimal marketPrice;

    private Integer stock;

    private String unit;

    private String tags;
}