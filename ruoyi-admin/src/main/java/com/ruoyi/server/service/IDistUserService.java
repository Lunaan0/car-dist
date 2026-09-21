package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DistUserChangeLogQueryDTO;
import com.ruoyi.server.entity.dto.DistUserEmployeeUpdateDTO;
import com.ruoyi.server.entity.dto.DistUserManageQueryDTO;
import com.ruoyi.server.entity.dto.DistUserManageSaveDTO;
import com.ruoyi.server.entity.dto.DistUserParentBindDTO;
import com.ruoyi.server.entity.dto.DistUserPasswordResetDTO;
import com.ruoyi.server.entity.dto.DistUserRegionUpdateDTO;
import com.ruoyi.server.entity.dto.DistUserStatusUpdateDTO;
import com.ruoyi.server.entity.dto.DistUserTreeChildrenQueryDTO;
import com.ruoyi.server.entity.dto.DistUserTreeSearchQueryDTO;
import com.ruoyi.server.entity.dto.OwnerUserManageQueryDTO;
import com.ruoyi.server.entity.dto.OwnerUserManageSaveDTO;
import com.ruoyi.server.entity.dto.OwnerUserStatusUpdateDTO;
import com.ruoyi.server.entity.vo.DistUserArchiveVO;
import com.ruoyi.server.entity.vo.DistUserChangeLogVO;
import com.ruoyi.server.entity.vo.DistUserDashboardVO;
import com.ruoyi.server.entity.vo.DistUserManageVO;
import com.ruoyi.server.entity.vo.DistUserOptionVO;
import com.ruoyi.server.entity.vo.DistUserTreeNodeVO;
import com.ruoyi.server.entity.vo.DistUserTreeLoadVO;
import com.ruoyi.server.entity.vo.DistUserTreeSearchVO;
import com.ruoyi.server.entity.vo.OwnerUserManageVO;
import com.ruoyi.common.exception.ServiceException;

import java.util.List;

/**
 * 分销成员与组织关系管理服务。
 *
 * 并在涉及父子关系时同步维护组织闭包表。后台查询还应叠加当前操作人的数据范围限制。</p>
 */
public interface IDistUserService extends IService<DistUser> {

    /**
     * 获取 App 当前用户并统一处理失效登录态和已删除用户。
     *
     * <p>维修、救援等 App 业务都需要相同校验。放在已有用户服务中复用，避免各业务服务复制
     * 查询与异常文案，同时保持原接口错误提示不变。</p>
     */
    default DistUser getRequiredAppUser(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        DistUser user = getById(distUserId);
        if (user == null) {
            throw new ServiceException("当前用户不存在");
        }
        return user;
    }

    IPage<DistUserManageVO> listManagePage(DistUserManageQueryDTO query);

    DistUserDashboardVO getDashboard();

    List<DistUserTreeNodeVO> getOrganizationTree();

    DistUserTreeLoadVO getOrganizationTreeEntry();

    List<DistUserTreeNodeVO> getOrganizationTreeChildren(DistUserTreeChildrenQueryDTO query);

    DistUserTreeSearchVO searchOrganizationTree(DistUserTreeSearchQueryDTO query);

    DistUserArchiveVO getArchive(Long id);

    DistUserManageVO getManageInfo(Long id);

    List<DistUserOptionVO> getParentOptions(Integer level, Long excludeUserId);

    List<DistUserOptionVO> getStoreReferrerOptions();

    void addDistUser(DistUserManageSaveDTO dto);

    void editDistUser(DistUserManageSaveDTO dto);

    void resetAppPassword(DistUserPasswordResetDTO dto);

    /** App 首次设置代理密码，不暴露密码密文。 */
    void setInitialAppPassword(Long userId, String password);

    void updateEmployeeFlag(DistUserEmployeeUpdateDTO dto);

    void bindParent(DistUserParentBindDTO dto);

    void updateRegion(DistUserRegionUpdateDTO dto);

    void updateStatus(DistUserStatusUpdateDTO dto);

    /** 组织账号由跨业务事务创建后刷新闭包关系。 */
    void refreshOrganizationRelations();

    void removeDistUser(Long[] ids);

    IPage<DistUserChangeLogVO> listChangeLogs(DistUserChangeLogQueryDTO query);

    List<DistUser> getSubordinates(Long userId);

    List<DistUser> traceUpline(Long userId);

    /** 沿扫码建立的推广关系向上追溯，和后台组织树 parentId 保持隔离。 */
    List<DistUser> tracePromotionUpline(Long userId);

    boolean countByPromotionCode(String code);

    /** 按唯一推广码查询推荐人，供注册和推广入口复用。 */
    DistUser getByPromotionCode(String code);

    /**
     * 绑定当前用户的推广人，推荐关系一经绑定不可变更。
     *
     * @return true 表示本次完成新绑定；false 表示已绑定同一推广人（幂等命中）
     */
    boolean bindPromoter(Long distUserId, String promotionCode);

    IPage<OwnerUserManageVO> listOwnerManagePage(OwnerUserManageQueryDTO query);

    OwnerUserManageVO getOwnerManageInfo(Long id);

    void editOwnerUser(OwnerUserManageSaveDTO dto);

    void updateOwnerUserStatus(OwnerUserStatusUpdateDTO dto);
}
