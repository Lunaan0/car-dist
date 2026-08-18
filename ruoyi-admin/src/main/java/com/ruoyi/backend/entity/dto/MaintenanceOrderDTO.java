package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 上门维保下单参数。
 * 这里保留为 DTO 而不是直接复用订单实体，避免 App 端把状态、金额、指派技师等后台字段一起传进来。
 */
@Data
@Schema(description = "上门维保下单参数")
public class MaintenanceOrderDTO {
    @NotNull(message = "服务车辆不能为空")
    @Schema(description = "本次服务车辆对应的已交付购车订单 ID；服务端会校验车主归属和实车绑定", example = "1001")
    private Long carOrderId;

    @NotEmpty(message = "至少选择一个服务项")
    @Schema(description = "选择的服务项 ID 列表", example = "[1,2]")
    private List<Long> serviceIds;

    @Schema(description = "联系人姓名，未传时默认取当前 App 用户姓名", example = "张三")
    @Size(max = 30, message = "联系人姓名长度不能超过30个字符")
    private String contactName;

    @Schema(description = "联系人手机号，未传时默认取当前 App 用户手机号", example = "13800138000")
    @Size(max = 20, message = "联系人手机号长度不能超过20个字符")
    private String contactPhone;

    @Schema(description = "预约日期", example = "2026-07-11")
    private LocalDate appointmentDate;

    @NotBlank(message = "预约时段不能为空")
    @Schema(description = "预约时段文案", example = "09:00")
    private String appointmentTime;

    @NotBlank(message = "上门地址不能为空")
    @Schema(description = "完整上门地址", example = "上海市浦东新区世纪大道100号")
    private String fullAddress;
}
