package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableId;

import com.ruoyi.backend.enums.CarOwnerType;
import com.ruoyi.backend.enums.UserRoleDistributorStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 用户推广角色身份表
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_user_role")
public class DistUserRole extends BaseEntity {
    /**
     * 用户ID(dist_user.id)
     */
    @TableId(value = "user_id", type = IdType.AUTO)
    private Long userId;

    /**
     * 是否品牌分销商(0否1是)
     */
    private Boolean isDistributor;

    /**
     * 品牌分销商状态 inactive/pending/effective/frozen/expired
        分别表示未启用、申请中、已生效、冻结、已失效。
     */
    private UserRoleDistributorStatus distributorStatus;

    /**
     * 品牌分销商申请时间
     */
    private LocalDateTime distributorApplyTime;

    /**
     * 品牌分销商生效时间
     */
    private LocalDateTime distributorEffectiveAt;

    /**
     * 品牌分销商失效时间
     */
    private LocalDateTime distributorExpireAt;

    /**
     * 激活时间，推广身份或推广能力被激活的时间
     */
    private LocalDateTime activatedAt;

    /**
     * 首次激活分销资格的购车订单。资格补偿和事件重放只认该冻结来源，
     * 不根据当前上下级关系或其他订单重新推导。
     */
    private Long distributorSourceOrderId;

    /** 与分销资格关联的综合购车/分销合同记录。 */
    private Long distributorContractRecordId;

    /** V2推荐里程碑按分销资格生效时冻结，后续总部调参不追溯既有资格。 */
    private String referralRuleVersion;
    private Integer referralWindowMonths;
    private Integer referralMilestoneTarget;
    private Long referralCarPriceLimitCents;

    /**
     * 车主类型
     * good_credit_delivered：好征信-提车
     *  bad_credit_pending：差征信-未提
     *   pure_promotion：纯推广
     */
    private CarOwnerType ownerType;

    /**
     * 是否营销主管(0否1是)
     */
    private Boolean isMarketingMgr;

    /**
     * 主管状态(not_qualified/qualified/pending_store_review/rejected/pending_contract/effective)。
     * 该字段是营销主管资格流程的唯一状态机，不能再使用基础账号的 job_status 承载待审核或待签合同状态。
     */
    private String mgrStatus;

    /**
     * 营销主管申请时间
     */
    private LocalDateTime mgrApplyTime;

    /**
     * 营销主管审核通过时间
     */
    private LocalDateTime mgrApprovedAt;

    /**
     * 营销主管审核人ID
     */
    private Long mgrApproverId;

    /**
     * 营销主管驳回原因
     */
    private String mgrRejectReason;

    /**
     * 已达标下单数
     */
    private Integer mgrOrderCount;

    /**
     * 目标下单数
     */
    private Integer mgrTargetCount;

    /**
     * 是否已签门店合作协议(0否1是)
     */
    private Boolean contractSigned;

    /**
     * 营销主管门店合作协议编号
     */
    private String mgrContractNo;

    /**
     * 营销主管合同文件地址
     */
    private String mgrContractUrl;

    /**
     * 营销主管合同签署时间
     */
    private LocalDateTime mgrContractSignedAt;

    /**
     * 主管正式生效时间
     */
    private LocalDateTime mgrEffectiveAt;
}
