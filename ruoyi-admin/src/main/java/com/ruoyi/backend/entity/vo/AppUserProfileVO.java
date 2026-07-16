package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * App 个人档案展示模型，同时返回原始数据和脱敏数据。
 *
 * <p>后端仅负责查询并返回数据库原始值，同时附带服务端统一口径的脱敏展示值；
 * 前端优先使用原始字段自行展示，脱敏值仅作为向后兼容的兜底。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 个人档案资料")
public class AppUserProfileVO {

    /* ---------- 原始字段 ---------- */

    @Schema(description = "真实姓名（原始值，未脱敏）")
    private String realNameRaw;

    @Schema(description = "身份证号（原始值，未脱敏）")
    private String idCardNoRaw;

    @Schema(description = "手机号（原始值，未脱敏）")
    private String phoneRaw;

    @Schema(description = "邮箱（原始值，未脱敏）")
    private String emailRaw;

    @Schema(description = "用户昵称")
    private String username;

    @Schema(description = "头像地址")
    private String avatar;

    @Schema(description = "用户角色类型编码：owner/salesman/store/district_agent/city_agent/province_agent")
    private String roleType;

    @Schema(description = "专属推广码")
    private String promotionCode;

    @Schema(description = "分发层级：1~6")
    private Integer level;

    @Schema(description = "注册时间，格式 yyyy-MM-dd HH:mm:ss")
    private String registeredAt;

    @Schema(description = "归属门店名称")
    private String storeName;

    @Schema(description = "省级名称")
    private String provinceName;

    @Schema(description = "市级名称")
    private String cityName;

    @Schema(description = "区级名称")
    private String districtName;

    @Schema(description = "上级用户名称")
    private String parentName;

    /* ---------- 脱敏展示字段（向后兼容，由服务端统一口径） ---------- */

    @Schema(description = "用于页面展示的姓名；已绑定时为真实姓名加先生或女士，未绑定时固定为李**")
    private String displayName;

    @Schema(description = "脱敏后的真实姓名；未绑定时固定为李**")
    private String realName;

    @Schema(description = "是否已完成姓名和身份证绑定")
    private Boolean identityBound;

    @Schema(description = "身份证脱敏展示值；未绑定时为空")
    private String maskedIdCardNo;

    @Schema(description = "脱敏手机号")
    private String phone;

    @Schema(description = "脱敏邮箱；未绑定时为空")
    private String maskedEmail;
}