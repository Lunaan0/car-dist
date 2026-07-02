package com.ruoyi.backend.entity.dto;

import com.ruoyi.backend.enums.CategoryType;
import lombok.Data;

@Data
public class DistAccessoryPageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String accessoryName;

    private CategoryType categoryType;

    private String status;
}
