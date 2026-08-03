package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 分公司主体后台展示对象，证件号码不返回完整值。 */
@Data
public class DistCompanyManageVO {
    private Long id;
    private Long parentId;
    private String parentName;
    private String companyType;
    private String companyName;
    private String shortName;
    private String unifiedSocialCreditCode;
    private String registeredAddress;
    private String businessScope;
    private String registeredCapital;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate establishedDate;
    private String provinceName;
    private String cityName;
    private String districtName;
    private String legalPersonName;
    private String maskedLegalPersonIdCardNo;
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
    private String status;
    private String remark;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
