package com.ruoyi.backend.entity.vo;
import lombok.Data;
import java.time.LocalDateTime;
@Data
public class AfterSaleCaseEventVO { private Long id; private String eventType; private String fromStatus; private String toStatus; private String eventContent; private String operatorName; private LocalDateTime createTime; }
