package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 后台可审计的电子签路由配置。
 *
     * <p>该表只控制“新合同选择哪个已发布流程”，不保存企宗密钥，也不会改写已冻结合同。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_electronic_sign_channel_config")
public class DistElectronicSignChannelConfig extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String configCode;
    private String providerCode;
    private String contractType;
    private String scopeType;
    private Long companyId;
    /** 可选业务类型匹配条件，空值表示适用于该合同类型的普通流程。 */
    private String matchBizType;
    private Integer priority;
    private Integer versionNo;
    /** DRAFT / VALIDATED / ENABLED / STOPPED / ARCHIVED. */
    private String status;
    private Long flowConfigId;
    private Integer flowConfigVersion;
    private String validationStatus;
    private String validationReport;
    private LocalDateTime validatedAt;
    private String enabledBy;
    private LocalDateTime enabledAt;
    private String stoppedBy;
    private LocalDateTime stoppedAt;
}
