package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicensePageDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.backend.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseStatisticsVO;
import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.ICarOrderLicenseService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 牌证办理业务实现。
 *
 * <p>工单只保存当前业务快照；所有审核、受理、选号、归档和完成动作均追加至订单流程日志，
 * 以便在不增加明细表的前提下复盘完整上牌过程。</p>
 */
@Service
@RequiredArgsConstructor
public class CarOrderLicenseServiceImpl implements ICarOrderLicenseService {

    private static final String PENDING_MATERIAL = "PENDING_MATERIAL";
    private static final String MATERIAL_REVIEW = "MATERIAL_REVIEW";
    private static final String MATERIAL_REJECTED = "MATERIAL_REJECTED";
    private static final String PROCESSING = "PROCESSING";
    private static final String SELECTED = "SELECTED";
    private static final String ARCHIVED = "ARCHIVED";
    private static final String COMPLETED = "COMPLETED";
    private static final Set<String> PROGRESS_STATUSES = Set.of(PENDING_MATERIAL, MATERIAL_REVIEW,
        MATERIAL_REJECTED, PROCESSING, SELECTED, ARCHIVED);

    private final CarOrderLicenseMapper licenseMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarOrderFlowLogMapper flowLogMapper;

    @Override
    public IPage<CarOrderLicensePageVO> listPage(CarOrderLicensePageDTO query) {
        CarOrderLicensePageDTO effective = query == null ? new CarOrderLicensePageDTO() : query;
        long pageNum = effective.getPageNum() == null || effective.getPageNum() < 1 ? 1 : effective.getPageNum();
        long pageSize = effective.getPageSize() == null || effective.getPageSize() < 1 ? 10 : Math.min(effective.getPageSize(), 100);
        return licenseMapper.selectManagePage(new Page<>(pageNum, pageSize), normalize(effective.getLicenseStatus()),
            normalize(effective.getOrderNo()), normalize(effective.getKeyword()), effective.getHandlerSysUserId());
    }

    @Override
    public CarOrderLicenseDetailVO getDetail(Long id) {
        CarOrderLicenseDetailVO detail = licenseMapper.selectManageDetail(id);
        if (detail == null) {
            throw new ServiceException("上牌工单不存在");
        }
        List<CarOrderFlowLog> logs = flowLogMapper.selectList(new LambdaQueryWrapper<CarOrderFlowLog>()
            .eq(CarOrderFlowLog::getOrderId, detail.getOrderId())
            .eq(CarOrderFlowLog::getStepCode, CarOrderCurrentStep.LICENSE_AUDIT)
            .orderByDesc(CarOrderFlowLog::getCreateTime));
        detail.setFlowLogs(logs == null ? Collections.emptyList() : logs);
        return detail;
    }

    @Override
    @Transactional
    public Long createForOrder(Long orderId) {
        if (orderId == null) {
            throw new ServiceException("购车订单ID不能为空");
        }
        CarOrderLicense existing = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId));
        if (existing != null) {
            return existing.getId();
        }
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("购车订单不存在");
        }
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        CarOrderLicense license = new CarOrderLicense();
        license.setOrderId(orderId);
        license.setVehicleId(info == null ? null : info.getVehicleId());
        license.setVin(info == null ? null : info.getVin());
        license.setLicenseStatus(PENDING_MATERIAL);
        license.setMaterialStatus(PENDING_MATERIAL);
        license.setHandlerSysUserId(SecurityUtils.getUserId());
        license.setCreateBy(SecurityUtils.getUsername());
        if (licenseMapper.insert(license) != 1) {
            throw new ServiceException("创建上牌工单失败");
        }
        if (info != null && info.getCurrentStep() != CarOrderCurrentStep.LICENSE_AUDIT) {
            info.setCurrentStep(CarOrderCurrentStep.LICENSE_AUDIT);
            orderInfoMapper.updateById(info);
        }
        appendLog(orderId, "创建上牌工单，等待提交上牌资料", CarOrderStatus.PENDING);
        return license.getId();
    }

    @Override
    @Transactional
    public void saveMaterials(CarOrderLicenseMaterialDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        if (StringUtils.isEmpty(dto.getMaterialUrls())) {
            throw new ServiceException("请先上传上牌资料");
        }
        license.setMaterialUrls(dto.getMaterialUrls());
        license.setMaterialRemark(normalize(dto.getMaterialRemark()));
        String status = normalize(dto.getMaterialStatus());
        if ("APPROVED".equals(status)) {
            license.setMaterialStatus("APPROVED");
            license.setLicenseStatus(PROCESSING);
            appendLog(license.getOrderId(), "上牌资料审核通过", CarOrderStatus.COMPLETED);
        } else if ("REJECTED".equals(status)) {
            if (StringUtils.isEmpty(license.getMaterialRemark())) {
                throw new ServiceException("驳回资料时必须填写补件原因");
            }
            license.setMaterialStatus("REJECTED");
            license.setLicenseStatus(MATERIAL_REJECTED);
            appendLog(license.getOrderId(), "上牌资料审核驳回：" + license.getMaterialRemark(), CarOrderStatus.PENDING);
        } else {
            license.setMaterialStatus(MATERIAL_REVIEW);
            license.setLicenseStatus(MATERIAL_REVIEW);
            appendLog(license.getOrderId(), "提交上牌资料，等待审核", CarOrderStatus.PROCESSING);
        }
        updateLicense(license);
    }

    @Override
    @Transactional
    public void updateProgress(CarOrderLicenseProgressDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        String status = normalize(dto.getLicenseStatus());
        if (!PROGRESS_STATUSES.contains(status)) {
            throw new ServiceException("不支持的上牌节点状态");
        }
        license.setLicenseStatus(status);
        if (StringUtils.hasText(dto.getAcceptanceNo())) {
            license.setAcceptanceNo(dto.getAcceptanceNo().trim());
        }
        if (StringUtils.hasText(dto.getAcceptanceVoucherUrl())) {
            license.setAcceptanceVoucherUrl(dto.getAcceptanceVoucherUrl().trim());
        }
        if (dto.getExpectedFinishTime() != null) {
            license.setExpectedFinishTime(dto.getExpectedFinishTime());
        }
        updateLicense(license);
        appendLog(license.getOrderId(), "上牌节点更新为：" + status + appendRemark(dto.getRemark()), CarOrderStatus.PROCESSING);
    }

    @Override
    @Transactional
    public void saveSelection(CarOrderLicenseSelectionDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        String plateNo = dto.getPlateNo().trim().toUpperCase();
        CarOrderLicense duplicate = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getPlateNo, plateNo).ne(CarOrderLicense::getId, license.getId()));
        if (duplicate != null) {
            throw new ServiceException("该车牌号已登记到其他上牌工单");
        }
        license.setPlateNo(plateNo);
        license.setSelectionMode(normalize(dto.getSelectionMode()));
        license.setSelectionTime(dto.getSelectionTime() == null ? LocalDateTime.now() : dto.getSelectionTime());
        license.setLicenseStatus(SELECTED);
        updateLicense(license);
        appendLog(license.getOrderId(), "选号登记完成：" + plateNo, CarOrderStatus.COMPLETED);
    }

    @Override
    @Transactional
    public void archive(CarOrderLicenseArchiveDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        license.setDrivingLicenseNo(normalize(dto.getDrivingLicenseNo()));
        license.setDrivingLicenseUrl(normalize(dto.getDrivingLicenseUrl()));
        license.setRegistrationArchiveUrls(normalize(dto.getRegistrationArchiveUrls()));
        license.setArchiveTime(LocalDateTime.now());
        license.setLicenseStatus(ARCHIVED);
        updateLicense(license);
        appendLog(license.getOrderId(), "行驶证及车辆备案资料已归档", CarOrderStatus.COMPLETED);
    }

    @Override
    @Transactional
    public void complete(Long id) {
        CarOrderLicense license = requireLicense(id);
        if (StringUtils.isEmpty(license.getPlateNo()) || StringUtils.isEmpty(license.getDrivingLicenseUrl())
            || StringUtils.isEmpty(license.getRegistrationArchiveUrls())) {
            throw new ServiceException("请完成车牌登记、行驶证归档和车辆备案后再完成上牌");
        }
        license.setLicenseStatus(COMPLETED);
        license.setCompletedTime(LocalDateTime.now());
        updateLicense(license);
        CarOrderInfo info = orderInfoMapper.selectById(license.getOrderId());
        if (info != null) {
            info.setCurrentStep(CarOrderCurrentStep.CAR_PREP);
            orderInfoMapper.updateById(info);
        }
        appendLog(license.getOrderId(), "上牌办理完成，订单流转至车辆整备", CarOrderStatus.COMPLETED);
    }

    @Override
    public CarOrderLicenseStatisticsVO statistics() {
        CarOrderLicenseStatisticsVO result = licenseMapper.selectStatistics();
        if (result == null) {
            result = new CarOrderLicenseStatisticsVO();
        }
        result.setTotalCount(result.getTotalCount() == null ? 0L : result.getTotalCount());
        result.setPendingMaterialCount(result.getPendingMaterialCount() == null ? 0L : result.getPendingMaterialCount());
        result.setProcessingCount(result.getProcessingCount() == null ? 0L : result.getProcessingCount());
        result.setCompletedCount(result.getCompletedCount() == null ? 0L : result.getCompletedCount());
        result.setOverdueCount(result.getOverdueCount() == null ? 0L : result.getOverdueCount());
        return result;
    }

    private CarOrderLicense requireLicense(Long id) {
        if (id == null) {
            throw new ServiceException("上牌工单ID不能为空");
        }
        CarOrderLicense license = licenseMapper.selectById(id);
        if (license == null) {
            throw new ServiceException("上牌工单不存在");
        }
        return license;
    }

    private void updateLicense(CarOrderLicense license) {
        license.setUpdateBy(SecurityUtils.getUsername());
        if (licenseMapper.updateById(license) != 1) {
            throw new ServiceException("更新上牌工单失败");
        }
    }

    private void appendLog(Long orderId, String description, CarOrderStatus status) {
        CarOrderFlowLog log = new CarOrderFlowLog();
        log.setOrderId(orderId);
        log.setStepCode(CarOrderCurrentStep.LICENSE_AUDIT);
        log.setStepDesc(description);
        log.setStepStatus(status);
        log.setCompletedTime(LocalDateTime.now());
        log.setOperatorId(SecurityUtils.getUserId());
        log.setOperatorName(SecurityUtils.getUsername());
        log.setCreateBy(SecurityUtils.getUsername());
        flowLogMapper.insert(log);
    }

    private String normalize(String value) {
        return StringUtils.isEmpty(value) ? null : value.trim();
    }

    private String appendRemark(String remark) {
        String normalized = normalize(remark);
        return normalized == null ? "" : "，" + normalized;
    }
}
