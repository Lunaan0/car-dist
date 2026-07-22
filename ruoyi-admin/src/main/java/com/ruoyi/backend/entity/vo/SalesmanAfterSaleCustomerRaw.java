package com.ruoyi.backend.entity.vo;

import lombok.Data;

/**
 * 业务员售后详情中的客户原始业务字段。
 *
 * <p>客户身份证号、登录密码、OpenID、推广码等字段不是售后跟进所必需，不能因“原始数据”要求泄露给业务员端。</p>
 */
@Data
public class SalesmanAfterSaleCustomerRaw {

    private Long id;

    private String username;

    private String realName;

    private String phone;

    private String avatar;
}
