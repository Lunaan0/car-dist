package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AfterSaleCaseCreateDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseHandleDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseQueryDTO;
import com.ruoyi.backend.entity.dto.AfterSaleMaintenanceCompleteDTO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseEventVO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.AfterSaleWorkbenchVO;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseEventMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.IAfterSaleCaseService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 售后案件负责跨业务编排，具体维保、救援和配件订单仍由各自模块执行。 */
@Service
@RequiredArgsConstructor
public class AfterSaleCaseServiceImpl implements IAfterSaleCaseService {
    private static final String PENDING = "pending";
    private static final String ASSIGNED = "assigned";
    private static final String PROCESSING = "processing";
    private static final String WAITING_CUSTOMER = "waiting_customer";
    private static final String CLOSED = "closed";
    private static final String CANCELLED = "cancelled";

    private final DistAfterSaleCaseMapper caseMapper;
    private final DistAfterSaleCaseEventMapper eventMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final DistUserMapper userMapper;

    @Override
    public IPage<AfterSaleCaseVO> listCases(AfterSaleCaseQueryDTO queryDTO) {
        AfterSaleCaseQueryDTO query = queryDTO == null ? new AfterSaleCaseQueryDTO() : queryDTO;
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : Math.min(query.getPageSize(), 50);
        IPage<DistAfterSaleCase> page = caseMapper.selectPage(new Page<>(pageNum, pageSize), new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(StringUtils.hasText(query.getCaseType()), DistAfterSaleCase::getCaseType, query.getCaseType())
            .eq(StringUtils.hasText(query.getCaseStatus()), DistAfterSaleCase::getCaseStatus, query.getCaseStatus())
            .eq(StringUtils.hasText(query.getPriority()), DistAfterSaleCase::getPriority, query.getPriority())
            .orderByDesc(DistAfterSaleCase::getUpdateTime));
        Page<AfterSaleCaseVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(item -> toVo(item, false)).collect(Collectors.toList()));
        return result;
    }

    @Override
    public AfterSaleCaseVO getCase(Long caseId) { return toVo(requireCase(caseId), true); }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCase(AfterSaleCaseCreateDTO createDTO) {
        validateCaseType(createDTO.getCaseType());
        validateWarrantyEligibility(createDTO);
        DistAfterSaleCase caseEntity = new DistAfterSaleCase();
        BeanUtils.copyProperties(createDTO, caseEntity);
        caseEntity.setCaseNo(generateCaseNo());
        caseEntity.setCaseType(createDTO.getCaseType().trim().toLowerCase());
        caseEntity.setSourceOrderType(trimToNull(createDTO.getSourceOrderType()));
        caseEntity.setTitle(createDTO.getTitle().trim());
        caseEntity.setContent(createDTO.getContent().trim());
        caseEntity.setPriority(normalizePriority(createDTO.getPriority()));
        caseEntity.setCaseStatus(PENDING);
        caseEntity.setSlaDueTime(createDTO.getSlaDueTime() == null ? LocalDateTime.now().plusHours(24) : createDTO.getSlaDueTime());
        caseEntity.setCreateBy(SecurityUtils.getUsername());
        caseMapper.insert(caseEntity);
        appendEvent(caseEntity.getId(), "create", null, PENDING, "创建售后案件：" + caseEntity.getContent());
        return caseEntity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleCase(AfterSaleCaseHandleDTO handleDTO) {
        DistAfterSaleCase caseEntity = requireCase(handleDTO.getCaseId());
        String target = handleDTO.getTargetStatus().trim().toLowerCase();
        if (!canTransition(caseEntity.getCaseStatus(), target)) throw new ServiceException("当前售后案件不能流转到目标状态");
        String previous = caseEntity.getCaseStatus();
        caseEntity.setCaseStatus(target);
        if (handleDTO.getHandlerSysUserId() != null) caseEntity.setHandlerSysUserId(handleDTO.getHandlerSysUserId());
        if (StringUtils.hasText(handleDTO.getHandlerName())) caseEntity.setHandlerName(handleDTO.getHandlerName().trim());
        if (CLOSED.equals(target) || CANCELLED.equals(target)) caseEntity.setClosedTime(LocalDateTime.now());
        caseEntity.setUpdateBy(SecurityUtils.getUsername());
        caseMapper.updateById(caseEntity);
        appendEvent(caseEntity.getId(), "status", previous, target, handleDTO.getContent().trim());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeMaintenance(AfterSaleMaintenanceCompleteDTO completeDTO) {
        if (completeDTO.getNextMaintenanceMileageKm() < completeDTO.getMileageKm()) {
            throw new ServiceException("下次建议保养里程不能小于当前里程");
        }
        DistMaintenanceOrder maintenance = maintenanceOrderMapper.selectById(completeDTO.getMaintenanceOrderId());
        if (maintenance == null || "1".equals(maintenance.getDelFlag())) throw new ServiceException("维保工单不存在");
        CarOrder order = orderMapper.selectById(completeDTO.getCarOrderId());
        if (order == null || !sameOwner(maintenance.getUserId(), order)) throw new ServiceException("维保工单与购车订单不属于同一车主");
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        if (info == null) throw new ServiceException("购车订单车辆档案不存在");
        info.setMileageKm(completeDTO.getMileageKm());
        info.setMileageUpdateTime(LocalDateTime.now());
        info.setMileageSource("maintenance");
        info.setMaintenanceRemainingKm(completeDTO.getNextMaintenanceMileageKm() - completeDTO.getMileageKm());
        orderInfoMapper.updateById(info);
        maintenance.setOrderStatus("3");
        maintenance.setUpdateBy(SecurityUtils.getUsername());
        maintenanceOrderMapper.updateById(maintenance);

        DistAfterSaleCase caseEntity = findOrCreateSourceCase("maintenance", maintenance.getId(), order.getId(), maintenance.getUserId(),
            "上门维保工单 " + maintenance.getOrderNo(), "维保服务已完工，已回写保养提醒里程");
        String previous = caseEntity.getCaseStatus();
        caseEntity.setCaseStatus(WAITING_CUSTOMER);
        caseEntity.setUpdateBy(SecurityUtils.getUsername());
        caseMapper.updateById(caseEntity);
        appendEvent(caseEntity.getId(), "maintenance_complete", previous, WAITING_CUSTOMER,
            StringUtils.hasText(completeDTO.getContent()) ? completeDTO.getContent().trim() : "维保完工，等待客户评价确认");
    }

    @Override
    public AfterSaleWorkbenchVO getWorkbench() {
        AfterSaleWorkbenchVO vo = new AfterSaleWorkbenchVO();
        vo.setPendingCount(caseMapper.selectCount(new LambdaQueryWrapper<DistAfterSaleCase>().eq(DistAfterSaleCase::getCaseStatus, PENDING)));
        vo.setProcessingCount(caseMapper.selectCount(new LambdaQueryWrapper<DistAfterSaleCase>().in(DistAfterSaleCase::getCaseStatus, ASSIGNED, PROCESSING)));
        vo.setWaitingCustomerCount(caseMapper.selectCount(new LambdaQueryWrapper<DistAfterSaleCase>().eq(DistAfterSaleCase::getCaseStatus, WAITING_CUSTOMER)));
        vo.setOverdueCount(caseMapper.selectCount(new LambdaQueryWrapper<DistAfterSaleCase>().lt(DistAfterSaleCase::getSlaDueTime, LocalDateTime.now()).notIn(DistAfterSaleCase::getCaseStatus, CLOSED, CANCELLED)));
        vo.setComplaintCount(caseMapper.selectCount(new LambdaQueryWrapper<DistAfterSaleCase>().eq(DistAfterSaleCase::getCaseType, "complaint").notIn(DistAfterSaleCase::getCaseStatus, CLOSED, CANCELLED)));
        return vo;
    }

    private DistAfterSaleCase findOrCreateSourceCase(String sourceType, Long sourceId, Long carOrderId, Long userId, String title, String content) {
        DistAfterSaleCase result = caseMapper.selectOne(new LambdaQueryWrapper<DistAfterSaleCase>().eq(DistAfterSaleCase::getSourceOrderType, sourceType).eq(DistAfterSaleCase::getSourceOrderId, sourceId).last("limit 1"));
        if (result != null) return result;
        result = new DistAfterSaleCase();
        result.setCaseNo(generateCaseNo()); result.setCaseType(sourceType); result.setSourceOrderType(sourceType); result.setSourceOrderId(sourceId); result.setCarOrderId(carOrderId); result.setUserId(userId); result.setTitle(title); result.setContent(content); result.setPriority("normal"); result.setCaseStatus(PROCESSING); result.setSlaDueTime(LocalDateTime.now().plusHours(24)); result.setCreateBy(SecurityUtils.getUsername());
        caseMapper.insert(result);
        appendEvent(result.getId(), "source_link", null, PROCESSING, "关联已有" + sourceType + "执行工单");
        return result;
    }

    private boolean sameOwner(Long maintenanceUserId, CarOrder order) { return maintenanceUserId != null && (maintenanceUserId.equals(order.getCustomerUserId()) || maintenanceUserId.equals(order.getUserId())); }
    /**
     * 质保案件必须关联已交付且仍在保的订单车辆。仅把案件类型标记为 warranty
     * 并不代表存在质保资格，因此这里在落库前统一阻断无效申请。
     */
    private void validateWarrantyEligibility(AfterSaleCaseCreateDTO createDTO) {
        if (!"warranty".equalsIgnoreCase(createDTO.getCaseType() == null ? null : createDTO.getCaseType().trim())) {
            return;
        }
        if (createDTO.getCarOrderId() == null) {
            throw new ServiceException("质保案件必须关联购车订单");
        }
        CarOrder order = orderMapper.selectById(createDTO.getCarOrderId());
        if (order == null || !sameOwner(createDTO.getUserId(), order)) {
            throw new ServiceException("购车订单不存在或不属于当前车主");
        }
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        if (order.getDeliveredTime() == null || info == null || info.getWarrantyYears() == null
            || info.getWarrantyYears() <= 0 || info.getWarrantyStartDate() == null || info.getWarrantyEndDate() == null) {
            throw new ServiceException("该车辆尚未启用整车质保，不能创建质保案件");
        }
        if (info.getWarrantyEndDate().isBefore(LocalDate.now())) {
            throw new ServiceException("该车辆整车质保已到期，不能创建质保案件");
        }
    }
    private boolean canTransition(String current, String target) { Map<String, Set<String>> map = Map.of(PENDING, Set.of(ASSIGNED, PROCESSING, CANCELLED), ASSIGNED, Set.of(PROCESSING, CANCELLED), PROCESSING, Set.of(WAITING_CUSTOMER, CLOSED, CANCELLED), WAITING_CUSTOMER, Set.of(PROCESSING, CLOSED)); return map.getOrDefault(current, Collections.emptySet()).contains(target); }
    private String normalizePriority(String priority) { return priority != null && Set.of("low", "normal", "high", "urgent").contains(priority) ? priority : "normal"; }
    private void validateCaseType(String type) { if (!Set.of("maintenance", "rescue", "accessory", "warranty", "complaint", "other").contains(type == null ? null : type.trim().toLowerCase())) throw new ServiceException("售后案件类型不合法"); }
    private DistAfterSaleCase requireCase(Long id) { DistAfterSaleCase result = caseMapper.selectById(id); if (result == null) throw new ServiceException("售后案件不存在"); return result; }
    private void appendEvent(Long caseId, String eventType, String fromStatus, String toStatus, String content) { DistAfterSaleCaseEvent event = new DistAfterSaleCaseEvent(); event.setCaseId(caseId); event.setEventType(eventType); event.setFromStatus(fromStatus); event.setToStatus(toStatus); event.setEventContent(content); event.setOperatorName(SecurityUtils.getUsername()); event.setCreateBy(SecurityUtils.getUsername()); eventMapper.insert(event); }
    private AfterSaleCaseVO toVo(DistAfterSaleCase source, boolean details) { AfterSaleCaseVO target = new AfterSaleCaseVO(); BeanUtils.copyProperties(source, target); DistUser user = source.getUserId() == null ? null : userMapper.selectById(source.getUserId()); target.setCustomerName(user == null ? null : (StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername())); if (details) target.setEvents(eventMapper.selectList(new LambdaQueryWrapper<DistAfterSaleCaseEvent>().eq(DistAfterSaleCaseEvent::getCaseId, source.getId()).orderByDesc(DistAfterSaleCaseEvent::getId)).stream().map(item -> { AfterSaleCaseEventVO vo = new AfterSaleCaseEventVO(); BeanUtils.copyProperties(item, vo); return vo; }).collect(Collectors.toList())); return target; }
    private String generateCaseNo() { String prefix = "AS" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")); long count = caseMapper.selectCount(new LambdaQueryWrapper<DistAfterSaleCase>().likeRight(DistAfterSaleCase::getCaseNo, prefix)); return prefix + String.format("%06d", count + 1); }
    private String trimToNull(String value) { return StringUtils.hasText(value) ? value.trim() : null; }
}
