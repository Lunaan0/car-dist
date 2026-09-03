package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 统一服务技师档案。
 * 一名 App 用户只允许登记一份档案，通过 serviceTypes 声明可承接上门维保、道路救援或两者；
 * 旧的两张技师表只作为历史数据保留，新增派单一律以本表为准。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_service_technician")
public class DistServiceTechnician extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** 历史档案来源；新申请为空。 */
    private String legacySource;
    /** 历史档案主键；新申请为空。 */
    private Long legacyId;
    private String name;
    private String phone;
    private String avatar;
    private Integer workYears;
    /** 逗号分隔：MAINTENANCE、RESCUE。 */
    private String serviceTypes;
    private String serviceArea;
    private String skillSummary;
    private String certificateUrls;
    /** PENDING、APPROVED、REJECTED。 */
    private String auditStatus;
    private String auditRemark;
    /** AVAILABLE、RESTING、DISABLED。仅审核通过的 AVAILABLE 技师可被派单。 */
    private String serviceStatus;
    private BigDecimal rating;
    /** 评分聚合总分；人工调整后以调整分数乘以当前权重作为新的累计基准。 */
    private BigDecimal ratingScoreTotal;
    /** 评分聚合权重。为零代表暂无评分；人工调整非零评分时至少保留一个基准权重。 */
    private Integer ratingWeightCount;
    /** 最近一次人工评分调整时间；用于保证下架历史评价不会反向破坏人工基准。 */
    private LocalDateTime ratingBaselineTime;
    /** 人工调整时递增的评分代次；订单评价按代次标记，避免使用秒级时间判断评分贡献。 */
    private Integer ratingEpoch;
    private Integer serviceCount;
    /** 人工调整累计服务数相对订单事实数量的偏移量。 */
    private Integer serviceCountAdjustmentOffset;
    private Integer rescueCount;
    private Integer maintenanceCount;
    /** 技师最近一次由 App 主动上报的 GCJ-02 经度。 */
    private BigDecimal currentLongitude;
    /** 技师最近一次由 App 主动上报的 GCJ-02 纬度。 */
    private BigDecimal currentLatitude;
    /** 位置上报时间，用于客户端识别追踪数据的新鲜度。 */
    private LocalDateTime locationUpdateTime;
    private String delFlag;

    /** 技能明细不落在主表，查询档案时由服务层按需填充。 */
    @TableField(exist = false)
    private List<DistServiceTechnicianSkill> skills;
}
