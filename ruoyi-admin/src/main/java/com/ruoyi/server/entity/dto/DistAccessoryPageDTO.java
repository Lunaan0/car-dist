package com.ruoyi.server.entity.dto;

import com.ruoyi.server.enums.CategoryType;
import lombok.Data;

@Data
public class DistAccessoryPageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String accessoryName;

    private CategoryType categoryType;

    private String status;
}
