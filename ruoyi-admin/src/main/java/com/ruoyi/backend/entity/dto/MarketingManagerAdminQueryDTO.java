package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 营销主管申请后台分页查询条件。 */
@Data
public class MarketingManagerAdminQueryDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    /** 姓名、账号或手机号模糊搜索。 */
    private String keyword;

    private Long storeId;

    /** pending_store_review/rejected/effective，未传时默认待审核。 */
    private String status;
}
