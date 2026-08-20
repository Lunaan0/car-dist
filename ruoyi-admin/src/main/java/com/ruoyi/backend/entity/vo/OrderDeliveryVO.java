package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 当前交付版本及其历史记录的原始业务事实。 */
@Data
public class OrderDeliveryVO {
    private Long id;
    private Integer revisionNo;
    private String status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime actualDeliveryTime;
    private Long deliveryEmployeeUserId;
    private String deliveryEmployeeName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submittedTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime customerConfirmedTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime rejectedTime;
    private String rejectedReason;
    private Boolean canEdit;
    private Boolean canSubmit;
    /** 仅最新一轮被客户退回时为 true，门店或后台可据此显式创建下一轮整改草稿。 */
    private Boolean canCreateRectification;
    private Boolean canOwnerConfirm;
    private List<OrderDeliveryMaterialVO> materials;
    /** 当前版本之前的只读交车资料，按轮次倒序返回，不包含当前版本。 */
    private List<OrderDeliveryVO> history;
}
