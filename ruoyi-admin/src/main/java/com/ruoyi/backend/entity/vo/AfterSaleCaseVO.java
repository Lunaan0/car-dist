package com.ruoyi.backend.entity.vo;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
@Data
public class AfterSaleCaseVO { private Long id; private String caseNo; private String caseType; private String sourceOrderType; private Long sourceOrderId; private Long carOrderId; private Long userId; private String customerName; private String title; private String content; private String priority; private String caseStatus; private Long handlerSysUserId; private String handlerName; private LocalDateTime slaDueTime; private LocalDateTime closedTime; private LocalDateTime createTime; private List<AfterSaleCaseEventVO> events; }
