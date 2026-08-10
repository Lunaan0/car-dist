package com.ruoyi.backend.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.CarOrderLicenseEvent;
import com.ruoyi.backend.entity.domain.CarOrderLicenseMaterial;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseActualFeeDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialReviewDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialSaveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicensePageDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.backend.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.backend.entity.dto.OwnerLicenseSelectionReviewDTO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseEventVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseMaterialVO;
import com.ruoyi.backend.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseStatisticsVO;
import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseEventMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMaterialMapper;
import com.ruoyi.backend.mapper.CarVehicleMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.ICarOrderLicenseService;
import com.ruoyi.backend.service.DepartmentTaskScopePolicy;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.service.PurchaseFeeFinalizationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 牌证资料审核、上牌节点、选号及归档的统一服务。
 *
 * <p>状态只能依次向前推进。资料、凭证和归档文件只持久化受控私有目录的对象键；
 * 每次动作写入独立事件表，订单流程日志仅写入创建和完成两个业务闭环节点。</p>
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
    private static final String REVIEW_PENDING = "PENDING";
    private static final String REVIEW_APPROVED = "APPROVED";
    private static final String REVIEW_REJECTED = "REJECTED";
    private static final String HANDLING_MODE_DEALER = "DEALER";
    private static final String HANDLING_MODE_SELF = "SELF";
    private static final String OWNER_SELECTION_VOUCHER = "OWNER_SELECTION_VOUCHER";
    private static final String MATERIAL_SOURCE_STAFF = "STAFF";
    private static final String MATERIAL_SOURCE_CUSTOMER = "CUSTOMER";
    private static final String REVIEW_TARGET_MATERIAL = "MATERIAL";
    private static final String REVIEW_TARGET_OWNER_SELECTION = "OWNER_SELECTION";
    private static final Set<String> REQUIRED_MATERIAL_TYPES = Set.of(
        "IDENTITY_PROOF", "VEHICLE_CERTIFICATE", "PURCHASE_INVOICE", "COMPULSORY_INSURANCE");

    private final CarOrderLicenseMapper licenseMapper;
    private final CarOrderLicenseMaterialMapper materialMapper;
    private final CarOrderLicenseEventMapper eventMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarOrderFlowLogMapper flowLogMapper;
    private final CarVehicleMapper carVehicleMapper;
    private final ObjectStorageService objectStorageService;
    private final PurchaseFeeFinalizationService purchaseFeeFinalizationService;
    private final BusinessOutboxService outboxService;

    @Override
    public IPage<CarOrderLicensePageVO> listPage(CarOrderLicensePageDTO query) {
        CarOrderLicensePageDTO effective = query == null ? new CarOrderLicensePageDTO() : query;
        long pageNum = PageUtils.normalizePageNum(effective.getPageNum());
        long pageSize = PageUtils.normalizePageSize(effective.getPageSize(), 10, 100);
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent();
        return licenseMapper.selectManagePage(new Page<>(pageNum, pageSize), trimToNull(effective.getLicenseStatus()),
            trimToNull(effective.getOrderNo()), trimToNull(effective.getKeyword()), effective.getHandlerSysUserId(), scope);
    }

    @Override
    public CarOrderLicenseDetailVO getDetail(Long id) {
        // 先完成数据范围校验，再加载订单和客户快照，避免越权请求参与详情查询。
        CarOrderLicenseDetailVO detail = licenseMapper.selectManageDetail(id, DepartmentTaskScopePolicy.resolveCurrent());
        if (detail == null) throw new ServiceException("上牌工单不存在");
        detail.setMaterials(listMaterials(id));
        Set<String> displayedOwnerPreferences = new HashSet<>();
        detail.setEvents(eventMapper.selectList(new LambdaQueryWrapper<CarOrderLicenseEvent>()
                .eq(CarOrderLicenseEvent::getLicenseId, id).orderByDesc(CarOrderLicenseEvent::getId))
            .stream()
            // 历史版本会因 App 重复点击写入相同偏好事件。审计表禁止删除，详情层仅折叠完全相同的重试记录。
            .filter(event -> !"OWNER_PREFERENCE".equals(event.getEventType())
                || displayedOwnerPreferences.add(event.getEventType() + "|" + event.getEventContent()))
            .map(this::toEventVo).collect(Collectors.toList()));
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createForOrder(Long orderId) {
        if (orderId == null) throw new ServiceException("购车订单ID不能为空");
        CarOrderLicense existing = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId));
        if (existing != null) return existing.getId();
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        assertOrderAccessible(order);
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (order.getDepositPaidTime() == null || order.getContractSignedTime() == null) {
            throw new ServiceException("定金支付且综合购车合同生效后才能创建牌证工单");
        }
        if (info == null) {
            throw new ServiceException("购车订单缺少车辆和价格快照");
        }
        validateVehicleSnapshot(orderId, info);
        info.setCurrentStep(CarOrderCurrentStep.LICENSE_AUDIT);
        orderInfoMapper.updateById(info);
        CarOrderLicense license = new CarOrderLicense();
        license.setOrderId(orderId);
        license.setVehicleId(info.getVehicleId());
        license.setVin(trimToNull(info.getVin()));
        license.setLicenseStatus(PENDING_MATERIAL);
        license.setMaterialStatus(PENDING_MATERIAL);
        license.setHandlerSysUserId(SecurityUtils.getUserId());
        license.setCreateBy(SecurityUtils.getUsername());
        try {
            if (licenseMapper.insert(license) != 1) {
                throw new ServiceException("创建上牌工单失败");
            }
        } catch (DuplicateKeyException exception) {
            // 订单唯一工单约束命中时，另一并发请求已先创建成功；直接返回该工单保证创建接口幂等。
            CarOrderLicense concurrentLicense = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
                .eq(CarOrderLicense::getOrderId, orderId).last("limit 1"));
            if (concurrentLicense == null) {
                throw exception;
            }
            return concurrentLicense.getId();
        }
        appendEvent(license.getId(), "CREATE", null, PENDING_MATERIAL, "创建上牌工单，等待提交资料");
        appendOrderLog(orderId, "创建上牌工单", CarOrderStatus.PROCESSING);
        return license.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addMaterial(Long licenseId, CarOrderLicenseMaterialSaveDTO dto) {
        CarOrderLicense license = requireLicense(licenseId);
        if (!Set.of(PENDING_MATERIAL, MATERIAL_REVIEW, MATERIAL_REJECTED).contains(license.getLicenseStatus())) {
            throw new ServiceException("当前上牌状态不能新增资料");
        }
        String materialType = dto.getMaterialType().trim().toUpperCase();
        if (!REQUIRED_MATERIAL_TYPES.contains(materialType)) {
            throw new ServiceException("资料类型不合法，必须为身份证明、车辆合格证、购车发票或交强险凭证");
        }
        String objectKey = requireObjectKey(dto.getObjectKey(), licenseId, "material", "上牌资料");
        boolean duplicated = materialMapper.selectCount(new LambdaQueryWrapper<CarOrderLicenseMaterial>()
            .eq(CarOrderLicenseMaterial::getLicenseId, licenseId)
            .eq(CarOrderLicenseMaterial::getObjectKey, objectKey)) > 0;
        if (duplicated) throw new ServiceException("该资料已登记到当前上牌工单");
        CarOrderLicenseMaterial material = new CarOrderLicenseMaterial();
        material.setLicenseId(licenseId);
        material.setMaterialType(materialType);
        material.setFileName(dto.getFileName().trim());
        material.setObjectKey(objectKey);
        material.setReviewStatus(REVIEW_PENDING);
        material.setCreateBy(SecurityUtils.getUsername());
        materialMapper.insert(material);
        String previous = license.getLicenseStatus();
        license.setLicenseStatus(MATERIAL_REVIEW);
        license.setMaterialStatus(MATERIAL_REVIEW);
        updateLicense(license, previous);
        appendEvent(licenseId, "MATERIAL_UPLOAD", previous, MATERIAL_REVIEW,
            "上传资料：" + materialTypeName(material.getMaterialType()));
        return material.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewMaterial(CarOrderLicenseMaterialReviewDTO dto) {
        CarOrderLicenseMaterial material = materialMapper.selectById(dto.getMaterialId());
        if (material == null) throw new ServiceException("上牌资料不存在");
        if (!REVIEW_PENDING.equals(material.getReviewStatus())) {
            throw new ServiceException("资料已完成审核，不能改判；需要补件请重新上传");
        }
        CarOrderLicense license = requireLicense(material.getLicenseId());
        if (!MATERIAL_REVIEW.equals(license.getLicenseStatus())) {
            throw new ServiceException("当前工单未处于资料审核阶段");
        }
        String reviewStatus = dto.getReviewStatus().trim().toUpperCase();
        if (!Set.of(REVIEW_APPROVED, REVIEW_REJECTED).contains(reviewStatus)) {
            throw new ServiceException("审核结果只能为APPROVED或REJECTED");
        }
        String remark = trimToNull(dto.getReviewRemark());
        if (REVIEW_REJECTED.equals(reviewStatus) && remark == null) {
            throw new ServiceException("驳回资料时必须填写补件原因");
        }
        if (materialMapper.update(null, new LambdaUpdateWrapper<CarOrderLicenseMaterial>()
            .eq(CarOrderLicenseMaterial::getId, material.getId())
            .eq(CarOrderLicenseMaterial::getReviewStatus, REVIEW_PENDING)
            .set(CarOrderLicenseMaterial::getReviewStatus, reviewStatus)
            .set(CarOrderLicenseMaterial::getReviewRemark, remark)
            .set(CarOrderLicenseMaterial::getReviewedBy, SecurityUtils.getUsername())
            .set(CarOrderLicenseMaterial::getReviewedTime, LocalDateTime.now())
            .set(CarOrderLicenseMaterial::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("资料已被其他审核操作处理，请刷新后重试");
        }
        String previous = license.getLicenseStatus();
        if (REVIEW_REJECTED.equals(reviewStatus)) {
            license.setLicenseStatus(MATERIAL_REJECTED);
            license.setMaterialStatus(REVIEW_REJECTED);
            appendEvent(license.getId(), "MATERIAL_REVIEW", previous, MATERIAL_REJECTED,
                "驳回资料：" + materialTypeName(material.getMaterialType()) + "，原因：" + remark);
        } else if (!hasPendingMaterial(license.getId()) && hasAllRequiredMaterialsApproved(license.getId())) {
            license.setMaterialStatus(REVIEW_APPROVED);
            appendEvent(license.getId(), "MATERIAL_REVIEW", previous, previous,
                "审核通过资料：" + materialTypeName(material.getMaterialType()) + "；资料核验完成");
        } else {
            appendEvent(license.getId(), "MATERIAL_REVIEW", previous, previous,
                "审核通过资料：" + materialTypeName(material.getMaterialType()));
        }
        updateLicense(license, previous);
    }

    @Override
    public List<CarOrderLicenseMaterialVO> listMaterials(Long licenseId) {
        CarOrderLicense license = requireLicense(licenseId);
        List<CarOrderLicenseMaterialVO> materials = materialMapper.selectList(new LambdaQueryWrapper<CarOrderLicenseMaterial>()
                .eq(CarOrderLicenseMaterial::getLicenseId, licenseId).orderByDesc(CarOrderLicenseMaterial::getId))
            .stream().map(this::toMaterialVo).collect(Collectors.toCollection(ArrayList::new));
        if (StringUtils.isNotEmpty(license.getOwnerSelectionVoucherObjectKey())) {
            /*
             * 客户自主选号凭证保存在牌证主表，并由独立的选号核验状态机管理。
             * 这里仅把它投影成资料审核行，不能复制到资料明细表，否则普通资料审核状态
             * 和选号核验状态会形成两个可信来源，驳回重提时也容易残留重复记录。
             */
            materials.add(0, toOwnerSelectionMaterialVo(license));
        }
        return materials;
    }

    @Override
    public String getPresignedObjectUrl(Long licenseId, String objectKey) {
        String key = trimToNull(objectKey);
        requireRegisteredObject(licenseId, key);
        return objectStorageService.createPresignedPreviewUrl(null, key);
    }

    @Override
    public String getPresignedDownloadUrl(Long licenseId, String objectKey) {
        String key = trimToNull(objectKey);
        CarOrderLicenseMaterial material = requireRegisteredObject(licenseId, key);
        String fileName = material == null ? key.substring(key.lastIndexOf('/') + 1) : material.getFileName();
        return objectStorageService.createPresignedDownloadUrl(null, key, fileName);
    }

    @Override
    public Path getObjectPreviewFile(Long licenseId, String objectKey) {
        String key = trimToNull(objectKey);
        requireRegisteredObject(licenseId, key);
        return objectStorageService.downloadPrivateObjectToTemporaryFile(null, key);
    }

    /** 校验文件属于当前经办范围内的牌证工单，并返回对应资料记录；工单快照文件没有资料记录时返回 null。 */
    private CarOrderLicenseMaterial requireRegisteredObject(Long licenseId, String objectKey) {
        CarOrderLicense license = requireLicense(licenseId);
        String key = trimToNull(objectKey);
        if (key == null || !key.startsWith("license/" + licenseId + "/")) {
            throw new ServiceException("文件不属于当前牌证工单");
        }
        boolean isSnapshotFile = key.equals(license.getAcceptanceVoucherObjectKey())
            || key.equals(license.getOwnerSelectionVoucherObjectKey())
            || key.equals(license.getDrivingLicenseObjectKey())
            || key.equals(license.getRegistrationArchiveObjectKey());
        CarOrderLicenseMaterial material = materialMapper.selectOne(new LambdaQueryWrapper<CarOrderLicenseMaterial>()
            .eq(CarOrderLicenseMaterial::getLicenseId, licenseId)
            .eq(CarOrderLicenseMaterial::getObjectKey, key)
            .last("limit 1"));
        if (!isSnapshotFile && material == null) throw new ServiceException("文件未登记到当前牌证工单");
        return material;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProgress(CarOrderLicenseProgressDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        String target = dto.getLicenseStatus().trim().toUpperCase();
        if (!PROCESSING.equals(target) || !MATERIAL_REVIEW.equals(license.getLicenseStatus())
            || !REVIEW_APPROVED.equals(license.getMaterialStatus()) || hasPendingMaterial(license.getId())
            || !hasAllRequiredMaterialsApproved(license.getId())) {
            throw new ServiceException("全部资料审核通过后，才能登记受理并进入办理中");
        }
        license.setAcceptanceNo(dto.getAcceptanceNo().trim());
        license.setAcceptanceVoucherObjectKey(requireObjectKey(dto.getAcceptanceVoucherObjectKey(), license.getId(), "voucher", "受理凭证"));
        license.setExpectedFinishTime(dto.getExpectedFinishTime());
        license.setLicenseStatus(PROCESSING);
        updateLicense(license, MATERIAL_REVIEW);
        appendEvent(license.getId(), "ACCEPTANCE", MATERIAL_REVIEW, PROCESSING,
            "已登记车管所受理号：" + license.getAcceptanceNo() + appendRemark(dto.getRemark()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveSelection(CarOrderLicenseSelectionDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        if (!PROCESSING.equals(license.getLicenseStatus())) {
            throw new ServiceException("仅办理中的工单可以登记选号");
        }
        String plateNo = dto.getPlateNo().trim().toUpperCase();
        if (plateNo.length() > 32 || plateNo.contains(" ")) throw new ServiceException("车牌号格式不正确");
        String handlingMode = trimToNull(license.getOwnerHandlingMode());
        if (!HANDLING_MODE_DEALER.equals(handlingMode) && !HANDLING_MODE_SELF.equals(handlingMode)) {
            throw new ServiceException("车主确认门店代办或自行选号后，才能登记最终车牌");
        }
        if (HANDLING_MODE_SELF.equals(handlingMode)) {
            if (!REVIEW_APPROVED.equals(license.getOwnerSelectionReviewStatus())) {
                throw new ServiceException("车主自主选号结果审核通过后才能登记最终车牌");
            }
            if (!plateNo.equalsIgnoreCase(license.getOwnerSubmittedPlateNo())) {
                throw new ServiceException("最终车牌必须与已核验的车主选号结果一致");
            }
        }
        CarOrderLicense duplicate = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getPlateNo, plateNo).ne(CarOrderLicense::getId, license.getId()));
        if (duplicate != null) throw new ServiceException("该车牌号已登记到其他上牌工单");
        license.setPlateNo(plateNo);
        license.setSelectionMode(trimToNull(dto.getSelectionMode()));
        license.setSelectionTime(dto.getSelectionTime() == null ? LocalDateTime.now() : dto.getSelectionTime());
        license.setLicenseStatus(SELECTED);
        updateLicense(license, PROCESSING);
        appendEvent(license.getId(), "PLATE_SELECTION", PROCESSING, SELECTED, "选号登记完成：" + plateNo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewOwnerSelection(OwnerLicenseSelectionReviewDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        if (!"SELF".equals(license.getOwnerHandlingMode())
            || !REVIEW_PENDING.equals(license.getOwnerSelectionReviewStatus())
            || StringUtils.isEmpty(license.getOwnerSubmittedPlateNo())
            || StringUtils.isEmpty(license.getOwnerSelectionVoucherObjectKey())) {
            throw new ServiceException("当前工单没有待核验的车主选号结果");
        }
        String reviewStatus = dto.getReviewStatus().trim().toUpperCase();
        if (!Set.of(REVIEW_APPROVED, REVIEW_REJECTED).contains(reviewStatus)) {
            throw new ServiceException("选号审核结果只能为APPROVED或REJECTED");
        }
        String remark = trimToNull(dto.getReviewRemark());
        if (REVIEW_REJECTED.equals(reviewStatus) && remark == null) {
            throw new ServiceException("驳回选号结果时必须填写原因");
        }
        LocalDateTime reviewedTime = LocalDateTime.now();
        int updated = licenseMapper.update(null, new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .eq(CarOrderLicense::getOwnerHandlingMode, "SELF")
            .eq(CarOrderLicense::getOwnerSelectionReviewStatus, REVIEW_PENDING)
            .isNotNull(CarOrderLicense::getOwnerSubmittedPlateNo)
            .isNotNull(CarOrderLicense::getOwnerSelectionVoucherObjectKey)
            .set(CarOrderLicense::getOwnerSelectionReviewStatus, reviewStatus)
            .set(CarOrderLicense::getOwnerSelectionReviewRemark, remark)
            .set(CarOrderLicense::getOwnerSelectionReviewedTime, reviewedTime)
            .set(CarOrderLicense::getUpdateBy, SecurityUtils.getUsername()));
        if (updated != 1) {
            // 同一待核验结果只能被处理一次，防止两个经办人同时操作时后提交的结果覆盖先提交的结果。
            throw new ServiceException("选号结果已由其他经办人处理，请刷新后查看");
        }
        appendEvent(license.getId(), "OWNER_SELECTION_REVIEW", license.getLicenseStatus(), license.getLicenseStatus(),
            REVIEW_APPROVED.equals(reviewStatus) ? "车主选号结果核验通过" : "车主选号结果被驳回：" + remark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordActualFees(CarOrderLicenseActualFeeDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        OrderActualFeeUpdateDTO feeUpdate = new OrderActualFeeUpdateDTO();
        feeUpdate.setOrderId(license.getOrderId());
        feeUpdate.setPurchaseTaxCents(dto.getPurchaseTaxCents());
        feeUpdate.setLicenseFeeCents(dto.getLicenseFeeCents());
        purchaseFeeFinalizationService.recordActualFees(feeUpdate);
        appendEvent(license.getId(), "ACTUAL_FEES_RECORDED", license.getLicenseStatus(),
            license.getLicenseStatus(), "购置税与上牌服务费最终实额已登记，等待车主确认");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void archive(CarOrderLicenseArchiveDTO dto) {
        CarOrderLicense license = requireLicense(dto.getLicenseId());
        if (!SELECTED.equals(license.getLicenseStatus())) throw new ServiceException("完成选号后才能归档行驶证和车辆备案资料");
        CarOrderInfo orderInfo = orderInfoMapper.selectById(license.getOrderId());
        if (orderInfo == null) {
            throw new ServiceException("购车订单缺少价格快照");
        }
        Long purchaseTaxCents = dto.getPurchaseTaxCents() != null
            ? dto.getPurchaseTaxCents() : orderInfo.getConfirmedPurchaseTaxCents();
        Long licenseFeeCents = dto.getLicenseFeeCents() != null
            ? dto.getLicenseFeeCents() : orderInfo.getConfirmedLicenseFeeCents();
        if (purchaseTaxCents == null) {
            throw new ServiceException("请先登记购置税实际金额");
        }
        if (licenseFeeCents == null) {
            throw new ServiceException("请先登记上牌服务费实际金额");
        }
        license.setDrivingLicenseNo(dto.getDrivingLicenseNo().trim());
        license.setDrivingLicenseObjectKey(requireObjectKey(dto.getDrivingLicenseObjectKey(), license.getId(), "archive", "行驶证"));
        license.setRegistrationArchiveObjectKey(requireObjectKey(dto.getRegistrationArchiveObjectKey(), license.getId(), "archive", "车辆备案资料"));
        if (Objects.equals(license.getDrivingLicenseObjectKey(), license.getRegistrationArchiveObjectKey())) {
            throw new ServiceException("行驶证与车辆备案资料不能使用同一份文件");
        }
        license.setArchiveTime(LocalDateTime.now());
        license.setLicenseStatus(ARCHIVED);
        updateLicense(license, SELECTED);
        // 后台订单页可能已经登记过实际费用。归档请求未携带费用时直接复用快照，
        // 避免重复写入把车主已确认的费用状态重新改为“待确认”。
        if (dto.getPurchaseTaxCents() != null || dto.getLicenseFeeCents() != null) {
            OrderActualFeeUpdateDTO feeUpdate = new OrderActualFeeUpdateDTO();
            feeUpdate.setOrderId(license.getOrderId());
            feeUpdate.setPurchaseTaxCents(dto.getPurchaseTaxCents());
            feeUpdate.setLicenseFeeCents(dto.getLicenseFeeCents());
            purchaseFeeFinalizationService.recordActualFees(feeUpdate);
        }
        appendEvent(license.getId(), "ARCHIVE", SELECTED, ARCHIVED, "行驶证及车辆备案资料已归档");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(Long id) {
        CarOrderLicense license = requireLicense(id);
        if (!ARCHIVED.equals(license.getLicenseStatus()) || StringUtils.isEmpty(license.getPlateNo())
            || StringUtils.isEmpty(license.getDrivingLicenseObjectKey())
            || StringUtils.isEmpty(license.getRegistrationArchiveObjectKey())) {
            throw new ServiceException("请完成选号、行驶证归档和车辆备案后再完成上牌");
        }
        CarOrderInfo info = orderInfoMapper.selectById(license.getOrderId());
        if (info == null) {
            throw new ServiceException("购车订单缺少流程快照");
        }
        license.setLicenseStatus(COMPLETED);
        license.setCompletedTime(LocalDateTime.now());
        updateLicense(license, ARCHIVED);
        // 上牌完成只允许从刚校验的上牌节点推进，不能用完整订单档案覆盖还款、里程等其他域字段。
        if (orderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, info.getOrderId())
            .eq(CarOrderInfo::getCurrentStep, CarOrderCurrentStep.LICENSE_AUDIT)
            .set(CarOrderInfo::getCurrentStep, CarOrderCurrentStep.CAR_PREP)) != 1) {
            throw new ServiceException("订单节点已变化，不能完成上牌工单");
        }
        appendEvent(license.getId(), "COMPLETE", ARCHIVED, COMPLETED, "上牌办理完成，订单流转至车辆整备");
        appendOrderLog(license.getOrderId(), "上牌办理完成，订单流转至车辆整备", CarOrderStatus.COMPLETED);
        outboxService.append(
            "car_order", license.getOrderId(), "LICENSE_COMPLETED",
            "LICENSE_COMPLETED:" + license.getOrderId(),
            java.util.Map.of("orderId", license.getOrderId(), "licenseId", license.getId(),
                "plateNo", license.getPlateNo())
        );
    }

    @Override
    public CarOrderLicenseStatisticsVO statistics() {
        CarOrderLicenseStatisticsVO result = licenseMapper.selectStatistics(DepartmentTaskScopePolicy.resolveCurrent());
        if (result == null) result = new CarOrderLicenseStatisticsVO();
        result.setTotalCount(result.getTotalCount() == null ? 0L : result.getTotalCount());
        result.setPendingMaterialCount(result.getPendingMaterialCount() == null ? 0L : result.getPendingMaterialCount());
        result.setProcessingCount(result.getProcessingCount() == null ? 0L : result.getProcessingCount());
        result.setCompletedCount(result.getCompletedCount() == null ? 0L : result.getCompletedCount());
        result.setOverdueCount(result.getOverdueCount() == null ? 0L : result.getOverdueCount());
        return result;
    }

    private CarOrderLicense requireLicense(Long id) {
        if (id == null) throw new ServiceException("上牌工单ID不能为空");
        CarOrderLicense license = licenseMapper.selectById(id);
        if (license == null) throw new ServiceException("上牌工单不存在");
        if (!SecurityUtils.isAdmin() && !Objects.equals(license.getHandlerSysUserId(), SecurityUtils.getUserId())) {
            throw new ServiceException("无权访问非本人经办的牌证工单");
        }
        return license;
    }

    private boolean hasPendingMaterial(Long licenseId) {
        return materialMapper.selectCount(new LambdaQueryWrapper<CarOrderLicenseMaterial>()
            .eq(CarOrderLicenseMaterial::getLicenseId, licenseId)
            .eq(CarOrderLicenseMaterial::getReviewStatus, REVIEW_PENDING)) > 0;
    }

    private boolean hasAllRequiredMaterialsApproved(Long licenseId) {
        // 一次读取全部必需资料并按类型汇总，避免必需资料类型增加时产生 N 次数据库查询。
        Map<String, Long> approvedCountByType = materialMapper.selectList(new LambdaQueryWrapper<CarOrderLicenseMaterial>()
                .eq(CarOrderLicenseMaterial::getLicenseId, licenseId)
                .in(CarOrderLicenseMaterial::getMaterialType, REQUIRED_MATERIAL_TYPES)
                .eq(CarOrderLicenseMaterial::getReviewStatus, REVIEW_APPROVED))
            .stream()
            .collect(Collectors.groupingBy(CarOrderLicenseMaterial::getMaterialType, Collectors.counting()));
        return REQUIRED_MATERIAL_TYPES.stream()
            .allMatch(type -> approvedCountByType.getOrDefault(type, 0L) > 0);
    }

    private void updateLicense(CarOrderLicense license, String expectedStatus) {
        license.setUpdateBy(SecurityUtils.getUsername());
        if (licenseMapper.update(license, new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .eq(CarOrderLicense::getLicenseStatus, expectedStatus)) != 1) {
            throw new ServiceException("工单状态已变化，请刷新后重试");
        }
    }

    private void appendEvent(Long licenseId, String eventType, String fromStatus, String toStatus, String content) {
        CarOrderLicenseEvent event = new CarOrderLicenseEvent();
        event.setLicenseId(licenseId);
        event.setEventType(eventType);
        event.setFromStatus(fromStatus);
        event.setToStatus(toStatus);
        event.setEventContent(content);
        event.setOperatorName(SecurityUtils.getUsername());
        event.setCreateBy(SecurityUtils.getUsername());
        eventMapper.insert(event);
    }

    /** 将资料类型枚举转换为后台时间线使用的中文名称，未知值保留原值便于兼容扩展类型。 */
    private String materialTypeName(String materialType) {
        if (materialType == null) {
            return "";
        }
        return switch (materialType) {
            case "IDENTITY_PROOF" -> "身份证明";
            case "VEHICLE_CERTIFICATE" -> "车辆合格证";
            case "PURCHASE_INVOICE" -> "购车发票";
            case "COMPULSORY_INSURANCE" -> "交强险凭证";
            case OWNER_SELECTION_VOUCHER -> "自主选号凭证";
            default -> materialType;
        };
    }

    /** 兼容历史事件记录：详情接口返回前，将事件内容中的英文资料枚举转换为中文。 */
    private String materialTypeNameInEvent(String eventContent) {
        if (eventContent == null) {
            return null;
        }
        return eventContent
            .replace("IDENTITY_PROOF", "身份证明")
            .replace("VEHICLE_CERTIFICATE", "车辆合格证")
            .replace("PURCHASE_INVOICE", "购车发票")
            .replace("COMPULSORY_INSURANCE", "交强险凭证")
            .replace(OWNER_SELECTION_VOUCHER, "自主选号凭证");
    }

    private void appendOrderLog(Long orderId, String description, CarOrderStatus status) {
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

    private CarOrderLicenseMaterialVO toMaterialVo(CarOrderLicenseMaterial source) {
        CarOrderLicenseMaterialVO target = new CarOrderLicenseMaterialVO();
        BeanUtils.copyProperties(source, target);
        target.setMaterialSource(MATERIAL_SOURCE_STAFF);
        target.setReviewTarget(REVIEW_TARGET_MATERIAL);
        return target;
    }

    private CarOrderLicenseMaterialVO toOwnerSelectionMaterialVo(CarOrderLicense license) {
        CarOrderLicenseMaterialVO target = new CarOrderLicenseMaterialVO();
        target.setMaterialType(OWNER_SELECTION_VOUCHER);
        target.setMaterialSource(MATERIAL_SOURCE_CUSTOMER);
        target.setReviewTarget(REVIEW_TARGET_OWNER_SELECTION);
        target.setFileName(ownerSelectionFileName(license.getOwnerSelectionVoucherObjectKey()));
        target.setObjectKey(license.getOwnerSelectionVoucherObjectKey());
        target.setReviewStatus(license.getOwnerSelectionReviewStatus());
        target.setReviewRemark(license.getOwnerSelectionReviewRemark());
        target.setReviewedTime(license.getOwnerSelectionReviewedTime());
        target.setCreateTime(license.getOwnerSelectionSubmittedTime());
        return target;
    }

    private String ownerSelectionFileName(String objectKey) {
        int fileNameStart = objectKey.lastIndexOf('/') + 1;
        String storedFileName = objectKey.substring(fileNameStart);
        int extensionStart = storedFileName.lastIndexOf('.');
        return extensionStart >= 0 && extensionStart < storedFileName.length() - 1
            ? "客户选号凭证" + storedFileName.substring(extensionStart)
            : "客户选号凭证";
    }

    private CarOrderLicenseEventVO toEventVo(CarOrderLicenseEvent source) {
        CarOrderLicenseEventVO target = new CarOrderLicenseEventVO();
        BeanUtils.copyProperties(source, target);
        target.setEventContent(materialTypeNameInEvent(source.getEventContent()));
        return target;
    }

    private String requireObjectKey(String value, Long licenseId, String category, String label) {
        String objectKey = trimToNull(value);
        if (objectKey == null || !objectKey.startsWith("license/" + licenseId + "/" + category + "/")) {
            throw new ServiceException(label + "必须通过牌证资料上传接口上传");
        }
        return objectKey;
    }

    private String appendRemark(String remark) {
        String normalized = trimToNull(remark);
        return normalized == null ? "" : "；" + normalized;
    }

    private void assertOrderAccessible(CarOrder order) {
        if (!SecurityUtils.isAdmin() && !Objects.equals(order.getHandlerSysUserId(), SecurityUtils.getUserId())) {
            throw new ServiceException("无权从当前订单创建牌证工单");
        }
    }

    private void validateVehicleSnapshot(Long orderId, CarOrderInfo info) {
        String vin = trimToNull(info.getVin());
        if (info.getVehicleId() == null || vin == null || !vin.matches("[A-HJ-NPR-Z0-9]{17}")) {
            throw new ServiceException("订单必须锁定具有有效VIN的实车后才能创建牌证工单");
        }
        CarVehicle vehicle = carVehicleMapper.selectById(info.getVehicleId());
        if (vehicle == null || !Objects.equals(vehicle.getLockedOrderId(), orderId)
            || !vin.equalsIgnoreCase(trimToNull(vehicle.getVin()))) {
            throw new ServiceException("订单实车锁定或VIN快照不一致，不能创建牌证工单");
        }
    }
}
