package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * App 个人档案展示模型。
 *
 * <p>身份证号、手机号和邮箱只返回服务端统一生成的脱敏值，避免前端缓存或日志意外保存完整敏感信息。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 个人档案资料")
public class AppUserProfileVO {

    @Schema(description = "用户ID")
    private Long id;

    @Schema(description = "用户昵称")
    private String username;

    @Schema(description = "头像对象键；客户端展示前需通过对象存储读取接口获取地址")
    private String avatar;

    @Schema(description = "用户角色类型编码：owner/salesman/store/district_agent/city_agent/province_agent")
    private String roleType;

    @Schema(description = "是否为门店正式员工")
    private Boolean storeEmployee;

    @Schema(description = "专属推广码")
    private String promotionCode;

    @Schema(description = "分发层级：1~6")
    private Integer level;

    @Schema(description = "注册时间，格式 yyyy-MM-dd HH:mm:ss")
    private String registeredAt;

    @Schema(description = "当前会话开始前的最近一次成功登录时间戳，单位毫秒；首次登录时为空")
    private Long lastLoginTime;

    @Schema(description = "归属门店名称")
    private String storeName;

    @Schema(description = "当前账号代表的工商主体 ID")
    private Long companyId;

    @Schema(description = "当前账号代表的工商主体名称")
    private String companyName;

    @Schema(description = "当前账号代表的工商主体层级")
    private String companyType;

    @Schema(description = "省级名称")
    private String provinceName;

    @Schema(description = "市级名称")
    private String cityName;

    @Schema(description = "区级名称")
    private String districtName;

    @Schema(description = "上级用户名称")
    private String parentName;

    /* ---------- 脱敏展示字段 ---------- */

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
