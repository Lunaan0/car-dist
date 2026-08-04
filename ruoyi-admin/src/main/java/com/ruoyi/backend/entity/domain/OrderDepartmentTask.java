package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 由不可变订单事件物化的跨部门工单。
 *
 * <p>继续复用历史 {@code dist_department_task} 表，避免为同一类部门待办再建一张平行表。
 * 历史字段仍由数据库保留，新编排逻辑只读写本实体明确声明的流程字段。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_department_task")
public class OrderDepartmentTask extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    /** 兼容历史表的稳定工单编号；新工单创建时必须显式生成。 */
    private String taskNo;
    private Long orderId;
    private String departmentType;
    private String taskType;
    private Integer taskRound;
    private String taskStatus;
    private String prerequisiteExpression;
    private Long handlerSysUserId;
    private Long handlerDeptId;
    private String blockingReason;
    private LocalDateTime dueTime;
    private LocalDateTime completedTime;
}
