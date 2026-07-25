package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "门店端保养提醒列表项")
public class AppStoreMaintenanceReminderVO {

    @Schema(description = "订单ID，作为列表主键", example = "1001")
    private Long id;

    @Schema(description = "客户姓名", example = "李先生")
    private String customerName;

    @Schema(description = "车牌前缀或标签文案，没有则返回空字符串", example = "浙A")
    private String customerTag;

    @Schema(description = "车牌后半段；若暂无车牌则回退为客户ID文本", example = "12345")
    private String customerId;

    @Schema(description = "车型展示文案，按品牌+车型+版本拼接", example = "宝马 5系 智驾Pro版")
    private String carModel;

    @Schema(description = "保养提醒主文案。当前无到期日期字段，因此展示剩余里程或超出里程说明", example = "剩余320km")
    private String expireDate;

    @Schema(description = "右侧徽章文案", example = "优先跟进")
    private String expireLabel;

    @Schema(description = "右侧徽章样式：badge-urgent/badge-warning/badge-normal", example = "badge-warning")
    private String expireClass;

    @Schema(description = "客户头像地址", example = "https://example.com/avatar.png")
    private String avatar;
}
