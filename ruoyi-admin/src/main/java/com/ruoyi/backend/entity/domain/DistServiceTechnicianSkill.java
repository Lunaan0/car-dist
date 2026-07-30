package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 技师单项技能的申报与审核记录。
 *
 * <p>一名技师可以多次补充不同技能；已审核通过的技能不会因为后续新增技能而失效。
 * 技能证明归属到具体技能，避免把一张拖车资质误用于新能源高压等其他高风险服务。</p>
 */
@Data
@Accessors(chain = true)
@TableName("dist_service_technician_skill")
public class DistServiceTechnicianSkill {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long technicianId;

    private String skillCode;

    private String skillName;

    private String certificateUrls;

    /** PENDING、APPROVED、REJECTED。 */
    private String auditStatus;

    private String auditRemark;

    private LocalDateTime auditTime;

    /** AVAILABLE：该技能可匹配新订单；RESTING：仅暂停该技能的新订单匹配，不影响其他技能和已接订单。 */
    private String serviceStatus;

    private String delFlag;
}
