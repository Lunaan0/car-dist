package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 救援订单
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_rescue_order")
public class DistRescueOrder extends BaseEntity {

    /**
     * 订单ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 救援服务ID
     */
    private Long serviceId;

    /**
     * 服务名称快照
     */
    private String serviceName;

    /** Skills frozen when the rescue order is created. */
    private String requiredSkillCodes;

    /**
     * 故障描述
     */
    private String faultDesc;

    /**
     * 经度
     */
    private BigDecimal longitude;

    /**
     * 纬度
     */
    private BigDecimal latitude;

    /**
     * 完整地址
     */
    private String fullAddress;

    /**
     * 联系人
     */
    private String contactName;

    /**
     * 联系人电话
     */
    private String contactPhone;

    /**
     * 指派救援师ID
     */
    private Long technicianId;

    /**
     * 派单时写入的门店快照。技师后续转店不应改变历史订单的数据归属和访问范围。
     */
    private Long storeId;

    /**
     * 技师距用户距离（km）
     */
    private BigDecimal distance;

    /**
     * 预计到达分钟数
     */
    private Integer estimatedArrivalMin;

    /**
     * 订单金额
     */
    private BigDecimal totalAmount;

    /** 下单时冻结的救援起步直接成本（元）。 */
    @JsonIgnore
    private BigDecimal costAmount;
    /** 下单时冻结的救援每公里直接成本（元）。 */
    @JsonIgnore
    private BigDecimal unitCostRate;

    /** 0未支付，1已支付；救援流程状态不能替代收款事实。 */
    private String payStatus;

    /** 成功支付所使用的方式，当前可记录 wechat，后续可扩展。 */
    private String payWay;

    /** 渠道确认成功的时间。 */
    private LocalDateTime paidTime;

    /**
     * 0待确认 1赶来中 2救援中 3已完成 4已取消
     */
    private String orderStatus;

    private String cancelReason;

    private LocalDateTime finishTime;

    /** 技师完成服务时提交的现场图片对象键 JSON 数组；未上传时为空。 */
    private String completionImages;

    /** 技师完成服务时填写的补充说明；未填写时为空。 */
    private String completionRemark;

    /**
     * 是否已评价：0否，1是。
     */
    private String reviewed;

    /**
     * 用户评分，取值范围为 1 至 5。
     */
    private Integer reviewScore;

    /**
     * 用户填写的评价内容。
     */
    private String reviewContent;

    /**
     * 评价图片地址 JSON 数组。当前仅预留数据库字段，暂不提供图片上传功能。
     */
    private String reviewImages;

    /**
     * 用户提交评价的时间。
     */
    private LocalDateTime reviewTime;

    /** App 评价删除标记：0 表示评价可见，1 表示评价已从 App 侧移除。 */
    private String reviewDeleted;

    /** 后台评价中心隐藏标记：0 表示显示，1 表示仅从后台评价中心隐藏。 */
    private String adminReviewDeleted;

    /** 评价已写入技师评分聚合：0否，1是。未关联技师的历史评价保持为 0。 */
    private String ratingApplied;

    /** 评价实际累计评分时的技师评分代次；下架时仅撤销同一代次的贡献。 */
    private Integer ratingApplyEpoch;

    /**
     * 逻辑删除标记：0 表示正常，2 表示已删除。订单记录保留用于对账，不执行物理删除。
     */
    @TableLogic(value = "0", delval = "2")
    private String delFlag;

    /** 后台订单中心隐藏标志：0显示，1隐藏；不影响用户端订单和分佣。 */
    private String adminDeleted;
}
