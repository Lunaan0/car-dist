package com.ruoyi.server.service.impl;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.dto.DistStoreContractProofUpdateDTO;
import com.ruoyi.server.entity.dto.DistStoreContractProofAppendDTO;
import com.ruoyi.server.entity.dto.DistStoreRegionUpdateDTO;
import com.ruoyi.server.service.DistAccessScopeService;
import com.ruoyi.server.utils.ContractDisplayText;
import com.ruoyi.server.mapper.DistStoreMapper;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.entity.vo.DistStoreManageVo;
import com.ruoyi.server.entity.vo.DistStoreManageExportVO;
import com.ruoyi.server.entity.vo.DistStoreDetailVO;
import com.ruoyi.server.entity.vo.DistStoreOptionVO;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;
import org.springframework.transaction.annotation.Transactional;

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
            formatStoreContractStatus(item.getContractStatus(), item.getContractUrl())));
        return result;
    }

    @Override
    public List<DistStoreManageExportVO> listExportData(String storeName, String status, String contractStatus) {
        List<Long> storeIds = distAccessScopeService.resolveScopedStoreIds(true);
        if (storeIds != null && storeIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return baseMapper.selectManageList(storeName, status, contractStatus, storeIds).stream()
            .map(this::toExportRow)
            .toList();
    }

    private DistStoreManageExportVO toExportRow(DistStoreManageVo store) {
        DistStoreManageExportVO row = new DistStoreManageExportVO();
        row.setId(store.getId());
        row.setStoreName(store.getStoreName());
        row.setManagerName(store.getManagerName());
        row.setManagerPhone(store.getManagerPhone());
        row.setPromotionSource(formatPromotionSource(store));
        row.setLocation(store.getLocation());
        String qualificationRegion = java.util.stream.Stream.of(
                store.getProvinceName(), store.getCityName(), store.getDistrictName())
            .filter(value -> value != null && !value.isBlank())
            .collect(java.util.stream.Collectors.joining(" / "));
        row.setQualificationRegion(qualificationRegion.isBlank() ? "区域待完善" : qualificationRegion);
        row.setContractStatus(formatStoreContractStatus(store.getContractStatus(), store.getContractUrl()));
        row.setContractProofCount(formatContractProofCount(store.getContractUrl()));
        row.setSignedTime(store.getSignedTime());
        row.setStatusText("1".equals(store.getStatus()) ? "停用" : "正常");
        return row;
    }

    private String formatPromotionSource(DistStoreManageVo store) {
        if (store.getReferrerName() == null || store.getReferrerName().isBlank()) {
            return "直营网点";
        }
        String roleText = switch (store.getReferrerRoleType() == null ? ""
            : store.getReferrerRoleType().toLowerCase(Locale.ROOT)) {
            case "owner" -> "分销客户";
            case "salesman" -> "业务员";
            case "store" -> "门店";
            default -> "推广人";
        };
        String sourceStore = store.getReferrerStoreName() == null || store.getReferrerStoreName().isBlank()
            ? "个人推广" : store.getReferrerStoreName();
        return store.getReferrerName() + "（" + roleText + "），" + sourceStore;
    }

    private String formatContractProofCount(String contractUrl) {
        if (contractUrl == null || contractUrl.isBlank()) {
            return "-";
        }
        long count = java.util.Arrays.stream(contractUrl.split(","))
            .map(String::trim)
            .filter(value -> !value.isEmpty())
            .count();
        return count == 0 ? "-" : count + "份";
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateContractProof(DistStoreContractProofUpdateDTO dto) {
        distAccessScopeService.assertStoreAccessible(dto.getId(), true);
        // 与审核入口共用行锁，避免两个补传请求同时读取同一版本后写出相同的新版本，
        // 也避免审核中的证明在合同生效前被替换。
        DistStore existing = baseMapper.selectByIdForUpdate(dto.getId());
        if (existing == null) {
            throw new ServiceException("门店不存在");
        }
        if ("signed".equalsIgnoreCase(existing.getContractStatus())
            || "cancelled".equalsIgnoreCase(existing.getContractStatus())) {
            // 已生效或已取消合同的证明属于业务事实，不能再借“补传”入口静默替换并绕过审核。
            throw new ServiceException("已签约或已取消门店的签约证明不允许修改");
        }
        String contractUrl = normalizeContractProofUrls(dto.getContractUrl());
        if (contractUrl.isEmpty()) {
            throw new ServiceException("请先上传签约证明");
        }
        String oldContractStatus = existing.getContractStatus();
        String contractStatus = "pending";
        int nextProofVersion = existing.getContractProofVersion() == null ? 1 : existing.getContractProofVersion() + 1;
        // 只更新证明地址、版本和待审核状态。客户端即使额外提交推荐人、签约时间等字段，也不会进入 DTO，
        // 更不会通过全实体 updateById 覆盖门店的系统事实。
        LambdaUpdateWrapper<DistStore> update = new LambdaUpdateWrapper<DistStore>()
            .eq(DistStore::getId, dto.getId());
        if (oldContractStatus == null) {
            update.isNull(DistStore::getContractStatus);
        } else {
            update.eq(DistStore::getContractStatus, oldContractStatus);
        }
        if (existing.getContractProofVersion() == null) {
            update.isNull(DistStore::getContractProofVersion);
        } else {
            update.eq(DistStore::getContractProofVersion, existing.getContractProofVersion());
        }
        // 旧状态也参与更新条件，避免证明上传与签约回调并发时把刚生效的 signed 状态覆盖为 pending。
        boolean updated = update(update
            .set(DistStore::getContractUrl, contractUrl)
            .set(DistStore::getContractStatus, contractStatus)
            .set(DistStore::getContractProofVersion, nextProofVersion)
            .set(DistStore::getContractProofSubmittedAt, java.time.LocalDateTime.now())
            .set(DistStore::getContractAuditByUserId, null)
            .set(DistStore::getContractAuditBy, null)
            .set(DistStore::getContractAuditTime, null)
            .set(DistStore::getContractAuditRemark, null)
            .set(DistStore::getUpdateBy, SecurityUtils.getUsername())
            .set(DistStore::getUpdateTime, java.time.LocalDateTime.now()));
        if (!updated) {
            throw new ServiceException("保存门店签约证明失败");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void appendContractProof(Long id, DistStoreContractProofAppendDTO dto) {
        distAccessScopeService.assertStoreAccessible(id, true);
        // 续传与审核共用行锁，保证追加附件时不会读取到正在变更的签约证明列表。
        DistStore existing = baseMapper.selectByIdForUpdate(id);
        if (existing == null) {
            throw new ServiceException("门店不存在");
        }
        if (!"signed".equalsIgnoreCase(existing.getContractStatus())) {
            throw new ServiceException("仅已签约门店支持续传证明");
        }
        String appendedUrls = normalizeContractProofUrls(dto.getContractUrl());
        if (appendedUrls.isEmpty()) {
            throw new ServiceException("请先上传续传证明");
        }
        // 将历史附件与本次新增附件统一去重并校验总数，避免前端绕过剩余数量限制。
        String mergedUrls = normalizeContractProofUrls(
            existing.getContractUrl() == null ? appendedUrls : existing.getContractUrl() + "," + appendedUrls);
        if (mergedUrls.length() > 2000) {
            throw new ServiceException("续传证明地址不能超过2000个字符");
        }
        boolean updated = update(new LambdaUpdateWrapper<DistStore>()
            .eq(DistStore::getId, id)
            // 使用锁内读取到的原始状态参与 CAS，兼容历史数据中可能存在的大写状态值。
            .eq(DistStore::getContractStatus, existing.getContractStatus())
            .set(DistStore::getContractUrl, mergedUrls)
            .set(DistStore::getUpdateBy, SecurityUtils.getUsername())
            .set(DistStore::getUpdateTime, java.time.LocalDateTime.now()));
        if (!updated) {
            throw new ServiceException("保存续传证明失败，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRegion(Long id, DistStoreRegionUpdateDTO dto) {
        distAccessScopeService.assertStoreAccessible(id, true);
        if (baseMapper.selectByIdForUpdate(id) == null) throw new ServiceException("门店不存在");
        String province = normalizeText(dto.getProvinceName());
        String city = normalizeText(dto.getCityName());
        String district = normalizeText(dto.getDistrictName());
        if ((city != null && province == null) || (district != null && city == null)) {
            throw new ServiceException("门店行政区域填写不完整，请按省、市、区县顺序选择");
        }
        validateRegionCodes(dto.getProvinceCode(), dto.getCityCode(), dto.getDistrictCode());
        boolean updated = update(new LambdaUpdateWrapper<DistStore>().eq(DistStore::getId, id)
            .set(DistStore::getProvinceName, province).set(DistStore::getCityName, city)
            .set(DistStore::getDistrictName, district).set(DistStore::getUpdateBy, SecurityUtils.getUsername())
            .set(DistStore::getUpdateTime, java.time.LocalDateTime.now()));
        if (!updated) throw new ServiceException("更新门店行政区域失败");
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void validateRegionCodes(String province, String city, String district) {
        province = normalizeText(province); city = normalizeText(city); district = normalizeText(district);
        if (province == null && city == null && district == null) return;
        if (province == null || city == null || !province.matches("\\d{2}") || !city.matches("\\d{4}")
            || (district != null && !district.matches("\\d{6}")) || !city.startsWith(province)
            || (district != null && !district.startsWith(city))) {
            throw new ServiceException("门店行政区编码填写不正确，请通过省市区级联选择");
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
            .eq(DistStore::getContractStatus, "signed")
            .orderByAsc(DistStore::getId));
    }

    @Override
    public DistStoreDetailVO getManageInfo(Long id) {
        distAccessScopeService.assertStoreAccessible(id, true);
        // 详情与列表共用同一份推广来源投影，推广门店优先读取荐店记录中的冻结事实。
        DistStoreManageVo store = baseMapper.selectManageById(id);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        DistStoreDetailVO detail = new DistStoreDetailVO();
        BeanUtils.copyProperties(store, detail);
        detail.setContractStatusText(formatStoreContractStatus(store.getContractStatus(), store.getContractUrl()));
        return detail;
    }

    /** 门店的 rejected 表示线下证明审核驳回，不复用电子签约“已拒签”的展示文案。 */
    private String formatStoreContractStatus(String status, String contractUrl) {
        if (status == null || status.isBlank()) {
            return ContractDisplayText.contractStatus("unsigned");
        }
        // 兼容历史上被电子签事件误推进的记录：只要仍有证明附件，管理端应按待审核展示。
        if ("pending_sign".equalsIgnoreCase(status)
            && contractUrl != null && !contractUrl.isBlank()) {
            return "待审核";
        }
        return "rejected".equalsIgnoreCase(status) ? "审核驳回" : ContractDisplayText.contractStatus(status);
    }

}
