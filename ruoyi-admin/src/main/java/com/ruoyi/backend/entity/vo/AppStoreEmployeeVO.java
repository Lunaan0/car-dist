package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 门店端人员列表和详情使用的脱敏视图。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppStoreEmployeeVO {
    private Long userId;
    private String name;
    private String phone;
    private String avatar;
    private String jobTitle;
    private String jobStatus;
    /** 当前成员是否等待店长同意加入。待确认成员不会计入在职人员，也不能登录。 */
    private Boolean pendingApproval;
    private Integer orderCount;
    private Integer dealCount;
    private Long salesAmountCents;
    private Long commissionCents;
    private Integer accessoryOrderCount;
    private Integer afterSaleOrderCount;
    private Integer homeServiceCount;
    private Integer rescueOrderCount;
}
