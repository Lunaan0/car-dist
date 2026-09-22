package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 集团及分公司主体主数据，企业身份与电子印章均由后台维护。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_company")
public class DistCompany extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long parentId;
    private String companyType;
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
    @JsonIgnore
    private String legalPersonIdCardNo;
    private String legalPersonPhone;
    private String businessLicenseObjectKey;
    private String businessLicenseFileName;
    private String sealObjectKey;
    private String sealFileName;
    /**
     * 企宗指定企业 OpenId。自有应用使用应用所属企业时允许用户清空该值，
     * 因此更新策略必须包含 NULL，避免 updateById 保留数据库中的旧配置。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String qizongOrganizationOpenId;
    private String qizongOrganizationName;
    private String qizongOperatorOpenId;
    private String qizongSignerName;
    private String qizongSignerMobile;
    private String qizongSealId;
    private String qizongStatus;
    private Long storeId;
    private String status;
}
