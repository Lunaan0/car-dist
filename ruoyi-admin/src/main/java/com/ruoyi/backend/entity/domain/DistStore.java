package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 分销门店表
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_store")
public class DistStore extends BaseEntity {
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
     * 对应dist_user.id（门店管理员账号）
     */
    private Long userId;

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

    /**
     * 状态（0正常 1停用）
     */
    private String status;
}
