package com.ruoyi.server.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;
import lombok.Data;

import java.util.Date;
import java.util.List;

/**
 * 后台港澳台实名注册审核记录。
 *
 * <p>证件号整体脱敏展示；完整号码仅在需要人工核验时通过证件照比对，接口不下发明文。</p>
 */
@Data
@Builder
public class DistRegistrationReviewVO {

    private Long id;

    private String username;

    private String realName;

    /** 手机号（含港澳台区号全格式或内地 11 位），整体返回供人工回访核对。 */
    private String phone;

    /** 手机号区号：86/852/853/886。 */
    private String phoneRegion;

    /** 证件类型代码：MAINLAND_ID/HK_MO_PERMIT/TW_PERMIT/RESIDENCE_PERMIT。 */
    private String idCardType;

    /** 证件类型中文名。 */
    private String idCardTypeMessage;

    /** 脱敏证件号：保留前 3 位和后 3 位（列表口径）。 */
    private String maskedIdCardNo;

    /** 完整证件号，供人工与证件照比对；仅详情接口返回，列表接口为空。 */
    private String idCardNo;

    /** 证件照预览地址（正反面）。 */
    private List<String> idCardImageUrls;

    /** 审核状态代码。 */
    private String auditStatus;

    /** 审核状态中文名。 */
    private String auditStatusMessage;

    /** 驳回原因/审核备注。 */
    private String auditRemark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
