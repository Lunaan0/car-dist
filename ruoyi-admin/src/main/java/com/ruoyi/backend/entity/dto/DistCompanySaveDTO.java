package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/** 后台维护集团或分公司主体的请求参数。 */
@Data
public class DistCompanySaveDTO {
    private Long id;
    private Long parentId;
    /** 门店升级申请允许先建立无上级主体，待对应层级代理账号建立后再补齐组织链。 */
    private Boolean allowUnboundParent;
    @NotBlank(message = "主体层级不能为空")
    private String companyType;
    @NotBlank(message = "主体名称不能为空")
    private String companyName;
    private String shortName;
    private String unifiedSocialCreditCode;
    private String registeredAddress;
    private String businessScope;
    private String registeredCapital;
    private LocalDate establishedDate;
    private String provinceName;
    private String cityName;
    private String districtName;
    private String legalPersonName;
    private String legalPersonIdCardNo;
    private String legalPersonPhone;
    private String businessLicenseObjectKey;
    private String businessLicenseFileName;
    private String sealObjectKey;
    private String sealFileName;
    private String tencentOrganizationId;
    private String tencentOrganizationName;
    private String tencentOperatorUserId;
    private String tencentSignerName;
    private String tencentSignerMobile;
    private String tencentSealId;
    private String tencentStatus;
    private Long storeId;
    @NotNull(message = "主体状态不能为空")
    private String status;
    private String remark;
}
