package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_message_notify_config")
public class DistMessageNotifyConfig extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String configCode;

    private String configName;

    private Integer configEnabled;

    private Integer appPushEnabled;

    private Integer smsEnabled;

    private Integer wechatEnabled;

    private String configDescription;
}
