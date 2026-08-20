package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.util.Date;

/**
 * 车主贷款资料视图。
 *
 * <p>对象存储键、审核人等后台字段不向 App 暴露；版本状态由后端明确返回，客户端不再通过
 * 同类型最大 ID 推断当前附件。</p>
 */
@Data
@Builder
public class OwnerLoanMaterialVO {
    private Long id;
    private String materialType;
    private String materialName;
    private String fileName;
    private String reviewStatus;
    private String reviewRemark;
    private Boolean isCurrent;
    private Long replacesMaterialId;
    private Date createTime;
}
