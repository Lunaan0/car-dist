package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import java.time.LocalDate;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 上门维保预约订单
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_maintenance_order")
public class DistMaintenanceOrder extends BaseEntity {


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
     * 预约创建时冻结的已交付购车订单 ID。后续完工必须使用该值，不能由操作人员改绑到车主名下的其他车辆。
     * 历史数据可能为空；迁移仅对能够唯一确定车辆的订单回填，无法确定时要求人工处理后再完工。
     */
    private Long carOrderId;

    /**
     * 预约创建时从购车订单档案冻结的实车 ID。与 carOrderId 一起校验，防止订单档案被错误替换后回写其他车辆里程。
     */
    private Long vehicleId;

    /**
     * 联系人
     */
    private String contactName;

    /**
     * 联系人电话
     */
    private String contactPhone;

    /**
     * 完整上门地址
     */
    private String fullAddress;

    /**
     * 预约日期
     */
    private LocalDate appointmentDate;

    /**
     * 预约时段，如 09:00
     */
    private String appointmentTime;

    /** Skills frozen when the appointment is created. */
    private String requiredSkillCodes;

    /**
     * 指派技师ID
     */
    private Long technicianId;

    /**
     * 派单时写入的门店快照。技师后续转店不应改变历史订单的数据归属和访问范围。
     */
    private Long storeId;

    /**
     * 预计时长（分钟）
     */
    private Integer estimatedDuration;

    /**
     * 服务费用
     */
    private BigDecimal serviceFee;

    /**
     * 订单总金额
     */
    private BigDecimal totalAmount;

    /**
     * 0待接单 1已接单 2服务中 3已完成 4已取消
     */
    private String orderStatus;

    /** Actual completion time, used for technician history ordering. */
    private LocalDateTime finishTime;

    /** 技师完成服务时提交的现场图片对象键 JSON 数组；未上传时为空。 */
    private String completionImages;

    /** 技师完成服务时填写的补充说明；未填写时为空。 */
    private String completionRemark;

    /**
     * 0未支付 1已支付
     */
    private String payStatus;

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
