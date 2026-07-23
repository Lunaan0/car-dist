package com.ruoyi.backend.entity.dto;

import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 业务员提交一次已完成的客户跟进。
 *
 * <p>本 DTO 不接收已有计划编号。一次实际沟通应在同一事务内写入执行日志，并在需要时
 * 创建下一次待执行计划，避免客户端拆分“创建未来计划”和“立即执行”两个请求导致时间冲突或遗留孤儿计划。</p>
 */
@Data
public class SalesLeadFollowCreateDTO {

    @NotNull(message = "跟进方式不能为空")
    private SalesLeadFollowMethod followMethod;

    @NotBlank(message = "跟进内容不能为空")
    @Size(max = 1000, message = "跟进内容不能超过1000个字符")
    private String followContent;

    @Size(max = 500, message = "跟进结果不能超过500个字符")
    private String followResult;

    /** 仅允许保存由当前业务员附件接口上传并经服务端归属校验的 ObjectKey，多个以逗号分隔。 */
    @Size(max = 2000, message = "附件对象键不能超过2000个字符")
    private String attachmentUrls;

    /** 不传时以服务端当前时间作为实际跟进时间。 */
    private LocalDateTime followedAt;

    /** 选填；填写后必须同步提供下次跟进事项。 */
    private LocalDateTime nextPlannedAt;

    @Size(max = 500, message = "下次跟进事项不能超过500个字符")
    private String nextPlanContent;
}
