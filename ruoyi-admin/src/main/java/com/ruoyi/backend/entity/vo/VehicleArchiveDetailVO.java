package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 一车一档聚合详情。 */
@Data
public class VehicleArchiveDetailVO {
    private OrderDetailVo order;
    private List<VehicleArchiveCategoryVO> categories = new ArrayList<>();
    private LocalDateTime financeFundedTime;

    /** 仅后台详情返回；App 响应保持为 order + categories。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private PurchaseInvoiceEligibilityVO invoiceEligibility;
}
