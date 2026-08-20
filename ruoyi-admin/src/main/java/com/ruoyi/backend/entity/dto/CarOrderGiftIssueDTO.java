package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 单项礼品确认发放参数。 */
@Data
public class CarOrderGiftIssueDTO {
    private LocalDateTime issuedTime;
}
