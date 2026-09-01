package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 分销门店表
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_store")
public class DistStore implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 门店ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 门店名称
     */
    private String storeName;

    /**
     * 对应dist_user.id（门店管理员账号）。后台创建门店账号时门店档案先落库，账号生成后再回填，期间允许为空。
     */
    private Long userId;

    /**
     * 推荐该门店的用户ID
     */
    private Long referrerUserId;

    /**
     * 关联推门店记录ID
     */
    private Long referralRecordId;

    /**
     * 省代用户ID
     */
    private Long provinceAgentId;

    /**
     * 市代用户ID
     */
    private Long cityAgentId;

    /**
     * 区县代用户ID
     */
    private Long districtAgentId;

    /**
     * 门店地址
     */
    private String location;

    /** 门店结构化地址，用于区域收益归属和省级资格统计。 */
    private String provinceName;
    private String cityName;
    private String districtName;

    /** 区县公司控制状态：pending/effective/suspended。 */
    private String districtControlStatus;

    /**
     * 合同状态 unsigned/pending/signed/cancelled
     */
    private String contractStatus;

    /**
     * 门店合作合同编号
     */
    private String contractNo;

    /**
     * 门店合作合同证明地址，多个文件使用英文逗号分隔；兼容历史单文件地址。
     */
    private String contractUrl;

    /** 签约证明版本。每次重新提交递增，审核时据此校验附件是否已被替换。 */
    private Integer contractProofVersion;

    /** 当前版本证明的提交时间。 */
    private LocalDateTime contractProofSubmittedAt;

    /** 最近一次合同证明审核的后台用户 ID。 */
    private Long contractAuditByUserId;

    /** 最近一次合同证明审核人账号。 */
    private String contractAuditBy;

    /** 最近一次合同证明审核时间。 */
    private LocalDateTime contractAuditTime;

    /** 最近一次审核意见；驳回时保存原因。 */
    private String contractAuditRemark;

    /**
     * 门店签约成功时间
     */
    private LocalDateTime signedTime;

    /**
     * 状态（0正常 1停用）
     */
    private String status;

    /**
     * 创建者
     */
    private String createBy;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新者
     */
    private String updateBy;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;

    /**
     * 备注
     */
    private String remark;


}
