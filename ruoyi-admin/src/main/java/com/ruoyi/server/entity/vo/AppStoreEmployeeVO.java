package com.ruoyi.server.entity.vo;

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
    /** 原始业务标记：true 为营销主管申请，false 为普通业务员加入申请。 */
    private Boolean marketingManagerApplication;
    /** 正式人员原始身份：sales_supervisor 或 salesman。 */
    private String staffRole;
    /** 待审核申请原始身份：sales_supervisor 或 salesman；正式人员为 null。 */
    private String applicationType;
    private Integer orderCount;
    private Integer dealCount;
    private Long salesAmountCents;
    private Long commissionCents;
    /** 当前统计周期内有效的推车转介绍人数，不含已取消记录。 */
    private Integer referralCount;
    /** 详情页各订单类型卡片的总数；列表中的 orderCount 仍保持购车订单口径。 */
    private Integer allOrderCount;
    private Integer carOrderCount;
    private Integer accessoryOrderCount;
    private Integer afterSaleOrderCount;
    private Integer homeServiceCount;
    private Integer rescueOrderCount;
}
