package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 推广团队关系闭包表
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_referral_team_tree")
public class DistReferralTeamTree implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 上级推广人ID
     */
    private Long ancestorUserId;

    /**
     * 下级成员ID
     */
    private Long descendantUserId;

    /**
     * 层级深度，1=直属，2=二级，以此类推
     */
    private Integer depth;

    /**
     * 层级路径，例如 6/8/15
     */
    private String path;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;


}
