package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistOrganizationTree;

import java.util.Collection;
import java.util.Set;

/**
 * 分销组织架构闭包表服务。
 *
 * <p>闭包表记录任意祖先与后代的关系，用于高效解析数据权限和团队范围。它是可再生派生数据，
 * 不能作为成员上下级关系的唯一事实来源；源数据始终以 {@link DistUser#getParentId()} 为准。</p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface IDistOrganizationTreeService extends IService<DistOrganizationTree> {

    /**
     * 从完整成员集合重建全部闭包关系。
     *
     * <p>该操作会替换现有关系数据，调用方必须传入完整成员集，不能用局部查询结果增量调用。</p>
     *
     * @param users 全部有效分销成员
     */
    void rebuildRelations(Collection<DistUser> users);

    /**
     * 查询指定成员的所有后代，不包含其自身。
     *
     * <p>闭包表为空或尚未重建时，可利用 {@code fallbackUsers} 按实时父子关系兜底遍历，
     * 保证数据范围校验在修复期间保持保守可用。</p>
     *
     * @param ancestorId 祖先成员主键
     * @param fallbackUsers 可选的完整成员集合
     * @return 后代成员主键集合
     */
    Set<Long> listDescendantIds(Long ancestorId, Collection<DistUser> fallbackUsers);
}
