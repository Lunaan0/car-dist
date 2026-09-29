package com.ruoyi.server.service;

import com.ruoyi.server.utils.ContractDisplayText;

import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.vo.AppStoreMineVO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 门店端个人中心服务。
 *
 * <p>保留状态编码供客户端判断，同时提供中文状态文案供直接展示。</p>
 */
@Service
@RequiredArgsConstructor
public class AppStoreMineService {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final AppAvatarService appAvatarService;

    /**
     * 查询门店个人中心信息。
     *
     * @param managerUserId 店长用户ID
     * @return 聚合的个人信息和门店信息
     */
    public AppStoreMineVO getStoreMineInfo(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }

        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null) {
            throw new ServiceException("所属门店不存在");
        }
        appAvatarService.normalizeStoredAvatarObjectKey(manager);

        return AppStoreMineVO.builder()
            .userId(manager.getId())
            .username(manager.getUsername())
            .realName(manager.getRealName())
            .avatar(manager.getAvatar())
            .phone(manager.getPhone())
            .roleType(manager.getRoleType() != null ? manager.getRoleType().name() : null)
            .level(manager.getLevel() != null ? manager.getLevel().getCode() : null)
            .jobStatus(manager.getJobStatus())
            .storeId(store.getId())
            .storeName(store.getStoreName())
            .storeLocation(store.getLocation())
            .storeContractStatus(store.getContractStatus() == null || store.getContractStatus().isBlank()
                ? "unsigned" : store.getContractStatus())
            .storeContractStatusText(ContractDisplayText.contractStatus(
                store.getContractStatus() == null || store.getContractStatus().isBlank()
                    ? "unsigned" : store.getContractStatus()))
            .storeStatus(store.getStatus())
            .build();
    }
}
