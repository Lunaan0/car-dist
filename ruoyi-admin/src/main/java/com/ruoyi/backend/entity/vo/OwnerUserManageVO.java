package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/** 车主后台管理展示模型，关系字段仅用于只读展示。 */
@Data
public class OwnerUserManageVO {
    private Long id;
    private String username;
    private String realName;
    private String phone;
    private String email;
    private String idCardNo;
    private String avatar;
    private Boolean status;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Boolean wechatBound;
    private Long referrerId;
    private String referrerName;
    private String storeName;
    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
