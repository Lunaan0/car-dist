package com.ruoyi.backend.service;

import java.util.List;

/**
 * 供应商无关的模板查询结果。
 *
 * <p>模板正文、控件定义和供应商原始字段不跨出适配层；合同后台只需要知道模板是否可用、
 * 当前版本以及可用于角色映射的角色键。这样既能在发起前完成联机校验，也不会把企宗
 * {@code recipientId} 等字段扩散到合同编排代码。</p>
 */
public record ElectronicSignTemplateDescription(
    String templateId,
    String templateName,
    String templateVersion,
    boolean enabled,
    List<Role> roles) {

    public ElectronicSignTemplateDescription {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }

    /** 模板角色的通用描述，roleKey 在适配层外只作为业务映射键使用。 */
    public record Role(
        String roleKey,
        String roleType,
        String roleName,
        Integer routingOrder,
        boolean promoter) {
    }
}
