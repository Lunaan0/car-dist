package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 分销组织架构关系表（闭包表）
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_organization_tree")
public class DistOrganizationTree implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 上级分销用户ID
     */
    private Long ancestorId;

    /**
     * 下级分销用户ID
     */
    private Long descendantId;

    /**
     * 层级深度（1-6，对应六级代理链路）
     */
    private Integer depth;

    /**
     * 路径，逗号分隔，如 1,2,3，用于快速查询子树
     */
    private String path;
}
