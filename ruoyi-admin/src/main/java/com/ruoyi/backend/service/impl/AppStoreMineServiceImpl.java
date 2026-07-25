package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppStoreMineVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.service.AppStoreMineService;
import com.ruoyi.backend.service.AppAvatarService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 门店端个人中心服务实现。
 *
 * <p>从 dist_user 和 dist_store 表读取原始字段，不做展示文案拼接或格式加工。</p>
 */
@Service
@RequiredArgsConstructor
public class AppStoreMineServiceImpl implements AppStoreMineService {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final AppAvatarService appAvatarService;

    @Override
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
            .storeContractStatus(store.getContractStatus())
            .storeStatus(store.getStatus())
            .build();
    }
}
