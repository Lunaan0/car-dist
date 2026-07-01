package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 分销代理快照表（下单时固化六级链路）
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_agent_snapshot")
public class DistAgentSnapshot implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 关联订单ID
     */
    private Long orderId;

    /**
     * 购车客户分销用户ID（车主）
     */
    private Long customerUserId;

    /**
     * 六级代理链路快照：[{"level":1,"user_id":1,"role":"salesman"},{"level":2,"user_id":2,"role":"store"},...,{"level":6,"user_id":6,"role":"admin"}]（不含车主）
     */
    private String chainOfSix;

    /**
     * 创建时间（即下单时间）
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

}
