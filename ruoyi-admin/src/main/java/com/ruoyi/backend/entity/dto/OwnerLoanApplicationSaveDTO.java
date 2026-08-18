package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 车主填写的贷款申请表；订单和申请金额由服务端生成。 */
@Data
public class OwnerLoanApplicationSaveDTO {
    @NotBlank(message = "本人姓名不能为空")
    @Size(min = 2, max = 50, message = "本人姓名长度必须为2至50个字符")
    @Pattern(regexp = "^[\\u4e00-\\u9fa5A-Za-z· ]+$", message = "本人姓名只能包含中文、英文、空格和间隔号")
    private String applicantName;
    @NotBlank(message = "联系电话不能为空") @Pattern(regexp = "^1[3-9]\\d{9}$", message = "联系电话格式不正确")
    private String applicantPhone;
    @NotBlank(message = "身份证号码不能为空") @Pattern(regexp = "^(\\d{15}|\\d{17}[0-9Xx])$", message = "身份证号码格式不正确")
    private String applicantIdCardNo;
    @NotBlank(message = "工作单位不能为空") @Size(max = 100, message = "工作单位不能超过100个字符")
    private String employerName;
    @NotBlank(message = "职位不能为空") @Size(max = 50, message = "职位不能超过50个字符")
    private String jobTitle;
    @NotBlank(message = "单位地址不能为空") @Size(min = 5, max = 200, message = "单位地址长度必须为5至200个字符")
    private String employerAddress;
    @NotBlank(message = "单位电话不能为空")
    @Pattern(regexp = "^(1[3-9]\\d{9}|0\\d{2,3}-?\\d{7,8})$", message = "单位电话格式不正确")
    private String employerPhone;
    @NotBlank(message = "住宅地址不能为空") @Size(min = 5, max = 200, message = "住宅地址长度必须为5至200个字符")
    private String residentialAddress;
    @NotBlank(message = "婚姻状态不能为空") @Pattern(regexp = "^(unmarried|married)$", message = "婚姻状态不正确")
    private String maritalStatus;
    @Size(max = 50, message = "配偶姓名不能超过50个字符")
    @Pattern(regexp = "^$|^[\\u4e00-\\u9fa5A-Za-z· ]{2,50}$", message = "配偶姓名只能包含中文、英文、空格和间隔号")
    private String spouseName;
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "配偶电话格式不正确")
    private String spousePhone;
    @NotBlank(message = "紧急联系人姓名不能为空")
    @Size(min = 2, max = 50, message = "紧急联系人姓名长度必须为2至50个字符")
    @Pattern(regexp = "^[\\u4e00-\\u9fa5A-Za-z· ]+$", message = "紧急联系人姓名只能包含中文、英文、空格和间隔号")
    private String emergencyContactName;
    @NotBlank(message = "与紧急联系人关系不能为空") @Size(min = 2, max = 30, message = "与紧急联系人关系长度必须为2至30个字符")
    private String emergencyContactRelation;
    @NotBlank(message = "紧急联系人电话不能为空") @Pattern(regexp = "^1[3-9]\\d{9}$", message = "紧急联系人电话格式不正确")
    private String emergencyContactPhone;
    @Size(max = 500, message = "其他信息不能超过500个字符")
    private String otherInfo;
}
