package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 业务员素材库分页结果。 */
@Data
public class SalesmanMaterialPageVO {

    private Long total;
    private Long pages;
    private Long current;
    private Long size;
    private List<SalesmanMaterialListVO> records;
}
