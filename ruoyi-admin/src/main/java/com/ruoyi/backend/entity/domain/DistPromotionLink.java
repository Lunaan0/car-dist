package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 业务员的渠道推广入口。个人推广码负责推荐关系归属；本表的 token 只用于区分投放渠道和统计转化。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_saleman_promotion_link")
public class DistPromotionLink extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 推广人 dist_user.id。 */
    private Long promoterId;

    /** 创建入口时冻结的个人推广码，避免推广码后续人工修改造成入口指向漂移。 */
    private String promotionCode;

    /** 渠道：wechat_scan/moments/poster/sea_share/other。 */
    private String channel;

    /** 用于二维码、小程序 scene 或分享链接的不可预测入口标识。 */
    private String linkToken;

    /** 入口状态：1 启用，0 停用。 */
    private Integer status;
}
