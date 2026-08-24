package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/** 私有附件短时访问地址。 */
@Data
@AllArgsConstructor
public class VehicleArchiveUrlVO {
    private String url;
    private LocalDateTime expireAt;
}
