package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** App 对外展示的基础运营配置，表中固定维护一条记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_app_config")
public class DistAppConfig extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO) private Long id;
    private String appName;
    private String appDescription;
    private String customerServicePhone;
    private String userAgreementType;
    private String userAgreementUrl;
    private String userAgreementContent;
    private String privacyPolicyType;
    private String privacyPolicyUrl;
    private String privacyPolicyContent;
}
