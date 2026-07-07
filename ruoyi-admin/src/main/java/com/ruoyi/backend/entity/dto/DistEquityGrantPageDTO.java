package com.ruoyi.backend.entity.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
public class DistEquityGrantPageDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String keyword;

    private Integer targetLevel;

    private String grantStatus;

    private String batchNo;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate effectiveDateStart;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate effectiveDateEnd;
}
