package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 车主学习中心固定分类配置。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_learning_category")
public class DistLearningCategory extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String categoryCode;
    private String categoryName;
    private String summary;
    private String footerTip;
    private String coverObjectKey;
    private Integer sortOrder;
    /** 0 启用，1 停用。 */
    private String status;
}

