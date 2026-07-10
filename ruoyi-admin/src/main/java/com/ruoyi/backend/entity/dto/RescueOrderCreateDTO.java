package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 道路救援下单参数。
 * 独立为 DTO 后，请求结构不会依附 controller 内部类，后续 service、文档和测试都可以直接复用。
 */
@Data
@Schema(description = "道路救援下单参数")
public class RescueOrderCreateDTO {

    @NotNull(message = "救援服务不能为空")
    @Schema(description = "救援服务 ID", example = "1")
    private Long serviceId;

    @Schema(description = "故障描述", example = "车辆抛锚，无法启动")
    @Size(max = 500, message = "故障描述长度不能超过500个字符")
    private String faultDesc;

    @Schema(description = "经度", example = "121.4737")
    private BigDecimal longitude;

    @Schema(description = "纬度", example = "31.2304")
    private BigDecimal latitude;

    @NotBlank(message = "救援地址不能为空")
    @Schema(description = "完整救援地址", example = "上海市浦东新区世纪大道100号")
    private String fullAddress;

    @Schema(description = "联系人姓名，未传时默认取当前 App 用户姓名", example = "张三")
    @Size(max = 30, message = "联系人姓名长度不能超过30个字符")
    private String contactName;

    @Schema(description = "联系人手机号，未传时默认取当前 App 用户手机号", example = "13800138000")
    @Size(max = 20, message = "联系人手机号长度不能超过20个字符")
    private String contactPhone;
}
