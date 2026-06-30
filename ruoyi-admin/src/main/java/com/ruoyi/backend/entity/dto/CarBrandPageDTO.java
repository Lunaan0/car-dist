package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class CarBrandPageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String brandName;

    private Integer status;
}