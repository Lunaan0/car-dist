package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_message_notify_template")
public class DistMessageNotifyTemplate extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String sceneCode;

    private String sceneName;

    private String businessTypeCode;

    private String businessTypeName;

    private String channelType;

    private Integer templateEnabled;

    private String signName;

    private String templateCode;

    private String pagePath;

    private String contentExample;

    private Integer sortOrder;
}
