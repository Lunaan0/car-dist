package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 分销用户绑定的提现银行卡。
 * <p>当前产品每位用户仅维护一张有效银行卡；提现申请创建时应将该记录复制到提现单快照，
 * 避免用户后续换卡影响已经进入审核流程的收款账户。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_user_bank_card")
public class DistUserBankCard extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String cardHolder;
    private String bankName;
    /**
     * 银行卡密文。数据库沿用历史列名 bank_card_no，但该列严禁保存或返回明文卡号。
     */
    @TableField("bank_card_no")
    @JsonIgnore
    private String bankCardCiphertext;
    private String status;
}
