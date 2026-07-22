package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import com.ruoyi.backend.enums.SalesLeadLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 业务员客户实际跟进日志台账。
 *
 * <p>返回实际沟通记录及定位客户所需快照，不返回业务员、门店、附件地址和审计字段。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesLeadFollowLogVO {
    private Long id;
    private Long leadId;
    private String customerName;
    private String customerPhone;
    private String desiredCarModelName;
    private SalesLeadLevel leadLevel;
    private SalesLeadFollowMethod followMethod;
    private String followContent;
    private String followResult;
    private LocalDateTime followedAt;
}
