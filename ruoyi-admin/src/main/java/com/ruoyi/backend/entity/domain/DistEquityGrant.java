package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDate;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 股权期权发放台账
 * </p>
 *
 * @author author
 * @since 2026-07-07
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_equity_grant")
public class DistEquityGrant extends BaseEntity {


    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 发放单号
     */
    private String grantNo;

    /**
     * 批次号
     */
    private String batchNo;

    /**
     * 合作主体用户ID
     */
    private Long targetUserId;

    /**
     * 合作主体层级：2门店 3区县代 4市代 5省代
     */
    private Integer targetLevel;

    /**
     * 合作主体岗位快照
     */
    private String targetRoleType;

    /**
     * 合作主体名称快照
     */
    private String targetName;

    /**
     * 合作主体账号快照
     */
    private String targetUsername;

    /**
     * 合作主体手机号快照
     */
    private String targetPhone;

    /**
     * 省份快照
     */
    private String provinceName;

    /**
     * 城市快照
     */
    private String cityName;

    /**
     * 区县快照
     */
    private String districtName;

    /**
     * 门店ID快照
     */
    private Long storeId;

    /**
     * 门店名称快照
     */
    private String storeName;

    /**
     * 股权额度
     */
    private BigDecimal equityAmount;

    /**
     * 期权额度
     */
    private BigDecimal optionAmount;

    /**
     * 赠送份额
     */
    private BigDecimal shareQuantity;

    /**
     * 生效日期
     */
    private LocalDate effectiveDate;

    /**
     * 锁定期(月)
     */
    private Integer lockMonths;

    /**
     * 解锁日期
     */
    private LocalDate unlockDate;

    /**
     * 兑付条件
     */
    private String payoutCondition;

    /**
     * 官方统一说明快照
     */
    private String officialNotice;

    /**
     * 状态：pending_effective待生效 locked锁定中 active已生效 revoked已作废
     */
    private String grantStatus;

    /** 作废不删除原台账，保留作废原因、操作人与时间以满足资本审计。 */
    private String revokeReason;
    private String revokedBy;
    private LocalDateTime revokedTime;

    /**
     * 赠送主体
     */
    private String grantSubject;

    /**
     * 发放操作人
     */
    private String grantedBy;

    /**
     * 补充说明
     */
    private String supplementaryRemark;

}
