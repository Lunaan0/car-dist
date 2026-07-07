package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

@Data
public class MaterialPageVO {

    private Long total;

    private Long pages;

    private Long current;

    private Long size;

    private List<MaterialAppVo> records;
}
