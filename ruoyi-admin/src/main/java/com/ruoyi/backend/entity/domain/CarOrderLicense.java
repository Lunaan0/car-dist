package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 购车订单的牌证办理记录。
 *
 * <p>一笔购车订单最多对应一条有效办理记录。资料明细及办理事件保存在独立表中，
 * 本表仅保留受理、选号、归档等当前快照。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_order_license")
public class CarOrderLicense extends BaseEntity {

    /** 上牌工单主键。 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 购车订单ID，关联 car_order.id；数据库唯一约束保证一单一条上牌工单。 */
    private Long orderId;

    /** 锁定实车ID，关联 car_vehicle.id；车辆尚未锁定时允许为空。 */
    private Long vehicleId;

    /** 车辆 VIN 快照，创建工单时从 car_order_info 写入，用于台账检索。 */
    private String vin;

    /** 当前上牌状态：待资料、资料审核、待补件、办理中、已选号、已归档、已完成。 */
    private String licenseStatus;

    /** 后台牌证经办人，关联 sys_user.user_id。 */
    private Long handlerSysUserId;

    /** 预计办结时间，用于超时工单统计与提醒。 */
    private LocalDateTime expectedFinishTime;

    /** 上牌工单实际办结时间；未完成时为空。 */
    private LocalDateTime completedTime;

    /** 资料审核状态：待提交、审核中、已通过、已驳回。 */
    private String materialStatus;

    /** 审核意见或补件原因；资料驳回时必须填写。 */
    private String materialRemark;

    /** 车管所受理号。 */
    private String acceptanceNo;

    /** 上牌受理、缴费等凭证的私有 OSS 对象键。 */
    @TableField("acceptance_voucher_object_key")
    private String acceptanceVoucherObjectKey;

    /** 选号方式，例如线上自编、随机选号、现场选号。 */
    private String selectionMode;

    /** 最终选号登记时间。 */
    private LocalDateTime selectionTime;

    /** 最终车牌号；数据库唯一约束避免同一车牌重复归档。 */
    private String plateNo;

    /** 行驶证编号。 */
    private String drivingLicenseNo;

    /** 已归档行驶证的私有 OSS 对象键。 */
    @TableField("driving_license_object_key")
    private String drivingLicenseObjectKey;

    /** 已归档车辆备案资料的私有 OSS 对象键。 */
    @TableField("registration_archive_object_key")
    private String registrationArchiveObjectKey;

    /** 行驶证及车辆备案资料完成归档的时间。 */
    private LocalDateTime archiveTime;
}
