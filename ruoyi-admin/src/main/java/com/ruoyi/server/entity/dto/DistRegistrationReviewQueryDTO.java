package com.ruoyi.server.entity.dto;

import lombok.Data;

/**
 * 后台港澳台实名注册审核列表查询条件。
 */
@Data
public class DistRegistrationReviewQueryDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    /** 审核状态：PENDING/APPROVED/REJECTED/AUTO_VERIFIED；默认查待审核。 */
    private String auditStatus = "PENDING";

    /** 手机号模糊查询。 */
    private String phone;

    /** 真实姓名模糊查询。 */
    private String realName;
}
