package com.ruoyi.backend.entity.vo;

import lombok.Data;

/**
 * 后台业务通知可导航的原始业务目标。
 *
 * <p>该对象只描述业务实体及其查询条件，不包含前端 URL。菜单树由数据库按账号权限动态生成，
 * 后端返回固定 URL 会在菜单调整或用户缺少页面权限时将客户端导向 404；前端应依据类型映射
 * 到已注册的路由名称，并在路由不存在时保留在通知中心。</p>
 */
@Data
public class SysBusinessNoticeNavigationTargetVO {
    /** 目标类型，例如 car_order、finance_case、service_order。 */
    private String type;
    /** 目标业务记录主键；仅在目标可由单个主键准确定位时返回。 */
    private Long id;
    /** 服务订单等需要进一步区分业务子类型时返回。 */
    private String subtype;
    /** 金融、保险、牌证等页面按订单号筛选时使用。 */
    private String businessNo;
}
