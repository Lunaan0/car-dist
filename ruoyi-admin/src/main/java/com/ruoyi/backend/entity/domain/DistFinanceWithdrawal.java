package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 财务提现申请及审核、付款登记。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_finance_withdrawal")
public class DistFinanceWithdrawal extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String withdrawalNo;

    /** APP 提现幂等键；与申请人组成唯一约束，防止重复点击创建多张提现单。 */
    private String clientRequestId;
    private Long applicantUserId;
    private String applicantName;
    /** 提现申请提交时冻结的银行卡绑定记录 ID，后续换卡不会影响正在审核的申请。 */
    private Long bankCardId;
    private String bankName;
    /** 提现时冻结的银行卡密文，兼容数据库历史列名 bank_card_no。 */
    @TableField("bank_card_no")
    @JsonIgnore
    private String bankCardCiphertext;
    private String cardHolder;
    private Long applyAmountCents;
    private String auditStatus;
    private String auditBy;
    private LocalDateTime auditTime;
    private String auditRemark;
    private String paidBy;
    private LocalDateTime paidTime;
    /** 付款凭证号与支付渠道，和冻结的收款账户快照共同构成付款证据。 */
    private String paymentVoucherNo;
    private String paymentChannel;
}
