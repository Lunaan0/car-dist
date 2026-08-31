package com.ruoyi.backend.service.impl;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.dto.DistStoreContractProofUpdateDTO;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.ContractDisplayText;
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

    private static final int MAX_CONTRACT_PROOF_FILES = 10;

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
        IPage<DistStoreManageVo> result = baseMapper.selectManagePage(page, storeName, status, contractStatus, storeIds);
        result.getRecords().forEach(item -> item.setContractStatusText(
            ContractDisplayText.contractStatus(item.getContractStatus())));
        return result;
    }

    @Override
    public void updateContractProof(DistStoreContractProofUpdateDTO dto) {
        distAccessScopeService.assertStoreAccessible(dto.getId(), true);
        DistStore existing = getById(dto.getId());
        if (existing == null) {
            throw new ServiceException("门店不存在");
        }
        String contractUrl = normalizeContractProofUrls(dto.getContractUrl());
        if (contractUrl.isEmpty()) {
            throw new ServiceException("请先上传签约证明");
        }
        String oldContractStatus = existing.getContractStatus();
        String contractStatus = "signed".equalsIgnoreCase(oldContractStatus)
            || "cancelled".equalsIgnoreCase(oldContractStatus)
            ? oldContractStatus : "pending";
        // 只更新证明地址和待签约状态。客户端即使额外提交推荐人、签约时间等字段，也不会进入 DTO，
        // 更不会通过全实体 updateById 覆盖门店的系统事实。
        LambdaUpdateWrapper<DistStore> update = new LambdaUpdateWrapper<DistStore>()
            .eq(DistStore::getId, dto.getId());
        if (oldContractStatus == null) {
            update.isNull(DistStore::getContractStatus);
        } else {
            update.eq(DistStore::getContractStatus, oldContractStatus);
        }
        // 旧状态也参与更新条件，避免证明上传与签约回调并发时把刚生效的 signed 状态覆盖为 pending。
        boolean updated = update(update
            .set(DistStore::getContractUrl, contractUrl)
            .set(DistStore::getContractStatus, contractStatus)
            .set(DistStore::getUpdateBy, SecurityUtils.getUsername())
            .set(DistStore::getUpdateTime, java.time.LocalDateTime.now()));
        if (!updated) {
            throw new ServiceException("保存门店签约证明失败");
        }
    }

    /**
     * 统一处理前端上传组件提交的逗号分隔地址：去除空白、过滤空项并保持首次出现顺序，
     * 避免用户重复选择同一文件后把无效数据写入门店记录。数量限制在服务端再次校验，
     * 防止绕过前端直接调用接口写入超出页面约定的附件数量。
     */
    private String normalizeContractProofUrls(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String[] parts = value.split(",", -1);
        Set<String> urls = new LinkedHashSet<>();
        for (String part : parts) {
            String url = part == null ? "" : part.trim();
            if (!url.isEmpty()) {
                urls.add(url);
            }
        }
        if (urls.size() > MAX_CONTRACT_PROOF_FILES) {
            throw new ServiceException("签约证明最多上传" + MAX_CONTRACT_PROOF_FILES + "个文件");
        }
        return String.join(",", urls);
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
        detail.setContractStatusText(ContractDisplayText.contractStatus(store.getContractStatus()));
        return detail;
    }

}
