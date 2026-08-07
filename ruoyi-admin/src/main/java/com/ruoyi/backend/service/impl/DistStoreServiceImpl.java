package com.ruoyi.backend.service.impl;

import java.util.Arrays;
import java.util.List;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.entity.vo.DistStoreManageVo;
import com.ruoyi.backend.entity.vo.DistStoreDetailVO;
import com.ruoyi.backend.entity.vo.DistStoreOptionVO;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;

@Service
@RequiredArgsConstructor
public class DistStoreServiceImpl extends ServiceImpl<DistStoreMapper, DistStore> implements IDistStoreService {

    private final DistAccessScopeService distAccessScopeService;

    @Override
    public IPage<DistStoreManageVo> listPage(Integer pageNum, Integer pageSize, String storeName, String status, String contractStatus) {
        Page<DistStoreManageVo> page = new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 10, 100));
        List<Long> storeIds = distAccessScopeService.resolveScopedStoreIds(true);
        if (storeIds != null && storeIds.isEmpty()) {
            page.setRecords(java.util.Collections.emptyList());
            page.setTotal(0);
            return page;
        }
        return baseMapper.selectManagePage(page, storeName, status, contractStatus, storeIds);
    }

    @Override
    public void addDistStore(DistStore distStore) {
        if (!checkStoreNameUnique(distStore)) {
            throw new ServiceException("新增门店失败，门店名称'" + distStore.getStoreName() + "'已存在");
        }
        normalizeContractState(distStore, true);
        distStore.setStatus(distStore.getStatus() == null ? "0" : distStore.getStatus());
        distStore.setCreateBy(SecurityUtils.getUsername());
        if (!save(distStore)) {
            throw new ServiceException("新增门店失败");
        }
    }

    @Override
    public void editDistStore(DistStore distStore) {
        distAccessScopeService.assertStoreAccessible(distStore.getId(), true);
        if (!checkStoreNameUnique(distStore)) {
            throw new ServiceException("修改门店失败，门店名称'" + distStore.getStoreName() + "'已存在");
        }
        normalizeContractState(distStore, false);
        distStore.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(distStore)) {
            throw new ServiceException("修改门店失败");
        }
    }

    @Override
    public void removeDistStore(Long[] ids) {
        for (Long id : ids) {
            distAccessScopeService.assertStoreAccessible(id, true);
        }
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除门店失败");
        }
    }

    @Override
    public List<DistStore> getAll() {
        List<Long> storeIds = distAccessScopeService.resolveScopedStoreIds(true);
        LambdaQueryWrapper<DistStore> qw = new LambdaQueryWrapper<>();
        qw.eq(DistStore::getStatus, "0");
        if (storeIds != null) {
            if (storeIds.isEmpty()) {
                return java.util.Collections.emptyList();
            }
            qw.in(DistStore::getId, storeIds);
        }
        qw.orderByDesc(DistStore::getCreateTime);
        return list(qw);
    }

    @Override
    public List<DistStoreOptionVO> listOptions() {
        return getAll().stream().map(store -> {
            DistStoreOptionVO option = new DistStoreOptionVO();
            option.setId(store.getId());
            option.setStoreName(store.getStoreName());
            return option;
        }).toList();
    }

    @Override
    public List<DistStore> listNationalSalesStores() {
        return list(new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getStatus, "0")
            .orderByAsc(DistStore::getId));
    }

    @Override
    public DistStoreDetailVO getManageInfo(Long id) {
        distAccessScopeService.assertStoreAccessible(id, true);
        DistStore store = getById(id);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        DistStoreDetailVO detail = new DistStoreDetailVO();
        BeanUtils.copyProperties(store, detail);
        return detail;
    }

    private boolean checkStoreNameUnique(DistStore distStore) {
        Long id = distStore.getId() != null ? distStore.getId() : -1L;
        return !exists(new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getStoreName, distStore.getStoreName())
            .ne(id != -1L, DistStore::getId, id));
    }

    /**
     * 签约证明只表示资料已提交，不能直接把门店认定为已签约。
     * 已签约、已取消由正式签约流程维护；普通新增或补传证明只在未上传和待审核之间流转。
     */
    private void normalizeContractState(DistStore distStore, boolean creating) {
        String contractUrl = distStore.getContractUrl();
        boolean hasProof = contractUrl != null && !contractUrl.trim().isEmpty();
        String currentStatus = distStore.getContractStatus();
        if (!creating && distStore.getId() != null) {
            DistStore existing = getById(distStore.getId());
            if (existing != null && ("signed".equalsIgnoreCase(existing.getContractStatus())
                || "cancelled".equalsIgnoreCase(existing.getContractStatus()))) {
                distStore.setContractStatus(existing.getContractStatus());
                return;
            }
        }
        if (currentStatus == null || currentStatus.isBlank()
            || "unsigned".equalsIgnoreCase(currentStatus) || "pending".equalsIgnoreCase(currentStatus)) {
            distStore.setContractStatus(hasProof ? "pending" : "unsigned");
        }
    }
}
