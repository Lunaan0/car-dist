package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.util.Date;
import java.util.List;

/** App 端推荐关系展示数据；不返回手机号、证件号等车主隐私字段。 */
@Data
@Builder
public class AppReferralRelationshipVO {

    private Long rootUserId;
    private Long focusUserId;
    private String focusUserName;
    private String focusAvatar;
    /** 仅业务员服务客户视图为 true，控制是否展示车主累计下单信息。 */
    private boolean orderSummaryVisible;
    private int directCount;
    private int extendedCount;
    /** 直接推荐达到展示上限时为 true，前端不应把当前数量理解为全部数量。 */
    private boolean directTruncated;
    /** 延伸推荐达到展示上限时为 true。 */
    private boolean truncated;
    private List<MemberVO> directMembers;
    private List<MemberVO> extendedMembers;

    @Data
    @Builder
    public static class MemberVO {
        private Long userId;
        private String displayName;
        private String avatar;
        private Long referrerUserId;
        private String referrerName;
        private String relationshipType;
        private String relationshipText;
        private int directReferralCount;
        /** 业务员可见范围内，该车主各类有效订单的累计下单金额，单位为分；车主端不下发。 */
        private Long orderTotalAmountCents;
        /** 与累计下单金额使用同一订单口径；车主端不下发。 */
        private Integer validOrderCount;
        private Date relationshipTime;
    }
}
