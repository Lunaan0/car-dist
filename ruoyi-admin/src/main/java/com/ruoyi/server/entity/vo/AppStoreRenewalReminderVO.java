package com.ruoyi.server.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/**
 * 门店端续保提醒列表项 VO。
 *
 * <p>字段与 {@link AppStoreMaintenanceReminderVO} 保持一致，
 * 前端共用同一套卡片展示结构，仅文案（保险到期 vs 保养到期）由页面区分。</p>
 */
@Data
@Builder
@Schema(description = "门店端续保提醒列表项")
public class AppStoreRenewalReminderVO {

    @Schema(description = "保单台账ID，作为列表主键", example = "2001")
    private Long id;

    @Schema(description = "所属购车订单ID，用于打开门店订单详情", example = "1001")
    private Long orderId;

    @Schema(description = "客户姓名", example = "李先生")
    private String customerName;

    @Schema(description = "车牌前缀或标签文案，没有则返回空字符串", example = "浙A")
    private String customerTag;

    @Schema(description = "车牌后半段；若暂无车牌则回退为客户ID文本", example = "12345")
    private String customerId;

    @Schema(description = "车型展示文案，按品牌+车型+版本拼接", example = "宝马 5系 智驾Pro版")
    private String carModel;

    @Schema(description = "保险到期日期，格式 yyyy-MM-dd", example = "2024-06-08")
    private String expireDate;

    @Schema(description = "右侧徽章文案，如 7天内 / 15天内 / 25天内", example = "7天内")
    private String expireLabel;

    @Schema(description = "右侧徽章样式：badge-urgent/badge-warning/badge-normal", example = "badge-urgent")
    private String expireClass;

    @Schema(description = "客户头像地址", example = "https://example.com/avatar.png")
    private String avatar;
}
