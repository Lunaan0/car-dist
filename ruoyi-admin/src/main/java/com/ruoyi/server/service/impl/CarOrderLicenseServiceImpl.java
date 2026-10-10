package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.CarOrderLicenseEvent;
import com.ruoyi.server.entity.domain.CarOrderLicenseMaterial;
import com.ruoyi.server.entity.domain.DistFreeCarRedemption;
import com.ruoyi.server.entity.domain.CarVehicle;
import com.ruoyi.server.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseActualFeeDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseMaterialReviewDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseTempPlateReviewDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseMortgageDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseTempPlateSaveDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseFormalDocRejectDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseFormalDocReviewDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseMaterialSaveDTO;
import com.ruoyi.server.entity.dto.CarOrderLicensePageDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.server.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OwnerLicenseSelectionReviewDTO;
import com.ruoyi.server.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.server.entity.vo.CarOrderLicenseEventVO;
import com.ruoyi.server.entity.vo.CarOrderLicenseMaterialVO;
import com.ruoyi.server.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.server.entity.vo.CarOrderLicenseStatisticsVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderLicenseEventMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMaterialMapper;
import com.ruoyi.server.mapper.DistFreeCarRedemptionMapper;
import com.ruoyi.server.mapper.CarVehicleMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.service.ICarOrderLicenseService;
import com.ruoyi.server.service.IOrderService;
import com.ruoyi.server.service.OrderDeliveryService;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.PurchaseFeeFinalizationService;
import com.ruoyi.server.service.PurchaseOrderFlowGuidanceService;
import com.ruoyi.server.service.PurchaseInvoiceEligibilityService;
import com.ruoyi.server.service.DistMessageNotifyService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import com.ruoyi.common.utils.bean.BeanUtils;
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
    public static final String PURCHASE_INVOICE_UPLOAD_PERMISSION = "dist:vehicle-archive:invoice-upload";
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
        "IDENTITY_PROOF", "VEHICLE_CERTIFICATE", "PURCHASE_INVOICE", "ENVIRONMENTAL_LIST",
        "COMPULSORY_INSURANCE", "COMMERCIAL_INSURANCE", "PERSONAL_ACCIDENT_INSURANCE");
    private static final Set<String> ALLOWED_MATERIAL_TYPES = Set.of(
        "IDENTITY_PROOF", "VEHICLE_CERTIFICATE", "PURCHASE_INVOICE", "ENVIRONMENTAL_LIST",
        "COMPULSORY_INSURANCE", "COMMERCIAL_INSURANCE", "PERSONAL_ACCIDENT_INSURANCE",
        "IMPORT_CUSTOMS_DECLARATION");

    private final CarOrderLicenseMapper licenseMapper;
    private final CarOrderLicenseMaterialMapper materialMapper;
    private final CarOrderLicenseEventMapper eventMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarVehicleMapper carVehicleMapper;
    private final ObjectStorageService objectStorageService;
    private final PurchaseFeeFinalizationService purchaseFeeFinalizationService;
    private final PurchaseOrderFlowGuidanceService purchaseOrderFlowGuidanceService;
    private final IBusinessOutboxService outboxService;
    private final OrderDeliveryService orderDeliveryService;
    private final IOrderService orderService;
    private final PurchaseInvoiceEligibilityService purchaseInvoiceEligibilityService;
    private final S3ObjectStorageProperties objectStorageProperties;
    private final DistFreeCarRedemptionMapper freeCarRedemptionMapper;
    private final DistMessageNotifyService messageNotifyService;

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
        detail.setDeliveryRecord(orderDeliveryService.getForLicenseDepartment(detail.getOrderId()));
        CarOrder order = orderMapper.selectById(detail.getOrderId());
        CarOrderInfo info = orderInfoMapper.selectById(detail.getOrderId());
        PurchaseOrderFlowGuidanceService.Guidance guidance = purchaseOrderFlowGuidanceService.resolve(order, info);
        detail.setFlowNextAction(guidance.nextAction());
        detail.setFlowBlockingReason(guidance.blockingReason());
        detail.setFlowResponsibleParty(guidance.responsibleParty());
        detail.setFlowTargetRoute(guidance.targetRoute());
        detail.setFlowTargetTab(guidance.targetTab());
        detail.setMissingFinalFeeItems(guidance.missingFinalFeeItems());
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
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        assertOrderAccessible(order);
        assertOrderNotCanceled(order);
        CarOrderLicense existing = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId));
        if (existing != null) return existing.getId();
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if ((!PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getDepositPaidTime() == null)
            || order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效且订单付款前置条件满足后才能创建牌证工单");
        }
        if (info == null) {
            throw new ServiceException("购车订单缺少车辆和价格快照");
        }
        validateVehicleSnapshot(orderId, info);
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
        outboxService.append(
            "car_order", orderId, "LICENSE_PROCESSING", "LICENSE_PROCESSING:" + orderId,
            java.util.Map.of("orderId", orderId, "licenseId", license.getId())
        );
        return license.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addMaterial(Long licenseId, CarOrderLicenseMaterialSaveDTO dto) {
        if (dto == null || !StringUtils.hasText(dto.getMaterialType())) {
            throw new ServiceException("资料类型不能为空");
        }
        String materialType = dto.getMaterialType().trim().toUpperCase();
        CarOrderLicense license;
        if ("PURCHASE_INVOICE".equals(materialType)) {
            assertPurchaseInvoiceUploadPermission();
            license = requireMutableInvoiceLicense(licenseId);
            purchaseInvoiceEligibilityService.assertEligible(license.getOrderId());
        } else {
            license = requireMutableLicense(licenseId);
        }
        if (!Set.of(PENDING_MATERIAL, MATERIAL_REVIEW, MATERIAL_REJECTED).contains(license.getLicenseStatus())) {
            throw new ServiceException("当前上牌状态不能新增资料");
        }
        if (!ALLOWED_MATERIAL_TYPES.contains(materialType)) {
            throw new ServiceException("资料类型不属于车辆上牌资料清单");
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
        material.setContentType(trimToNull(dto.getContentType()));
        material.setFileSize(dto.getFileSize());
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
        CarOrderLicense license = requireMutableLicense(material.getLicenseId());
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
    @Transactional(rollbackFor = Exception.class)
    public void reviewTempPlate(CarOrderLicenseTempPlateReviewDTO dto) {
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
        String previousStatus = license.getLicenseStatus();
        if (!Set.of("SELF", "DEALER").contains(trimToNull(license.getTempPlateMode()))) {
            throw new ServiceException("请先登记临牌办理方式");
        }
        if (!"PENDING".equals(license.getTempPlateReviewStatus())) {
            throw new ServiceException("当前临牌资料不在待审核状态");
        }
        String result = dto.getReviewStatus().trim().toUpperCase();
        if (!Set.of("APPROVED", "REJECTED").contains(result)) {
            throw new ServiceException("临牌审核结果只能为APPROVED或REJECTED");
        }
        String remark = trimToNull(dto.getReviewRemark());
        if ("REJECTED".equals(result) && remark == null) {
            throw new ServiceException("驳回临牌资料时必须填写原因");
        }
        if (StringUtils.isBlank(license.getTempPlateObjectKey())) {
            throw new ServiceException("请先上传临牌凭证");
        }
        license.setTempPlateReviewStatus(result);
        license.setTempPlateReviewRemark(remark);
        license.setTempPlateReviewedBy(SecurityUtils.getUsername());
        license.setTempPlateReviewedTime(LocalDateTime.now());
        if ("APPROVED".equals(result)) {
            license.setLicenseStatus("TEMP_PLATE_COMPLETED");
        } else {
            // 驳回后退回待补传，主状态变化同时充当并发审核的乐观锁，旧凭证不能被再次改判。
            license.setLicenseStatus("TEMP_PLATE_PENDING");
        }
        updateLicense(license, previousStatus);
        appendEvent(license.getId(), "TEMP_PLATE_REVIEW", previousStatus, license.getLicenseStatus(),
            "临牌资料" + ("APPROVED".equals(result) ? "审核通过" : "审核驳回：" + remark));
        if ("APPROVED".equals(result)) {
            appendTempPlateReleasedEvent(license, "APPROVED");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveTempPlate(CarOrderLicenseTempPlateSaveDTO dto) {
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
        String mode = trimToNull(license.getTempPlateMode());
        if (mode == null) mode = trimToNull(license.getOwnerHandlingMode());
        if (!"DEALER".equals(mode)) {
            throw new ServiceException("仅车主选择门店代办临牌后，后台才能上传临牌资料");
        }
        String submittedMode = trimToNull(dto.getTempPlateMode());
        if (submittedMode != null && !mode.equalsIgnoreCase(submittedMode)) {
            throw new ServiceException("后台不能修改车主选择的临牌办理方式");
        }
        String objectKey = requireObjectKey(dto.getObjectKey(), license.getId(), "temp-plate", "临牌凭证");
        String previous = license.getLicenseStatus();
        if (!Set.of("MATERIAL_REVIEW", "TEMP_PLATE_PENDING", "TEMP_PLATE_REVIEW").contains(previous)) {
            throw new ServiceException("当前牌证状态不能登记临牌");
        }
        if (!REVIEW_APPROVED.equals(license.getMaterialStatus()) || hasPendingMaterial(license.getId())
            || !hasAllRequiredMaterialsApproved(license.getId())) {
            throw new ServiceException("上牌资料全部审核通过后才能登记临牌");
        }
        license.setTempPlateMode("DEALER");
        String tempPlateNo = trimToNull(dto.getTempPlateNo());
        if (tempPlateNo != null && tempPlateNo.length() > 32) throw new ServiceException("临牌号码不能超过32个字符");
        if (tempPlateNo != null) license.setTempPlateNo(tempPlateNo.toUpperCase());
        license.setTempPlateObjectKey(objectKey);
        license.setTempPlateReviewStatus("PENDING");
        license.setTempPlateReviewRemark(null);
        license.setLicenseStatus("TEMP_PLATE_REVIEW");
        updateLicense(license, previous);
        appendEvent(license.getId(), "TEMP_PLATE_UPLOAD", previous, "TEMP_PLATE_REVIEW",
            "登记临牌凭证：" + dto.getFileName().trim());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMortgage(CarOrderLicenseMortgageDTO dto) {
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
        String previousStatus = license.getLicenseStatus();
        CarOrder order = orderMapper.selectById(license.getOrderId());
        if (order == null || !PaymentType.LOAN.equals(order.getPaymentType())) {
            throw new ServiceException("仅贷款订单需要办理抵押");
        }
        if (!"ARCHIVED".equals(license.getLicenseStatus()) && !"MORTGAGE_PENDING".equals(license.getLicenseStatus())
            && !"MORTGAGE_PROCESSING".equals(license.getLicenseStatus())) {
            throw new ServiceException("行驶证和绿本归档后才能办理抵押");
        }
        String status = trimToNull(dto.getMortgageStatus());
        status = status == null ? null : status.toUpperCase();
        if (!Set.of("PENDING", "PROCESSING", "COMPLETED").contains(status)) {
            throw new ServiceException("抵押状态不合法");
        }
        if (("ARCHIVED".equals(previousStatus) || "MORTGAGE_PENDING".equals(previousStatus))
            && !"PROCESSING".equals(status)) {
            throw new ServiceException("待抵押任务必须先进入办理中，不能直接完成");
        }
        if ("MORTGAGE_PROCESSING".equals(previousStatus) && !"COMPLETED".equals(status)) {
            throw new ServiceException("抵押办理中只能确认完成，不能回退或重复开始");
        }
        String certificateKey = trimToNull(dto.getMortgageCertificateObjectKey());
        if ("COMPLETED".equals(status)
            && (certificateKey == null || !Boolean.TRUE.equals(dto.getGreenBookSubmittedToBank()))) {
            throw new ServiceException("抵押完成必须上传抵押凭证并确认绿本已交银行");
        }
        if (certificateKey != null) {
            certificateKey = requireObjectKey(certificateKey, license.getId(), "mortgage", "抵押凭证");
        }
        license.setMortgageStatus(status);
        license.setMortgageCertificateObjectKey(certificateKey == null
            ? license.getMortgageCertificateObjectKey() : certificateKey);
        license.setGreenBookSubmittedToBank(Boolean.TRUE.equals(dto.getGreenBookSubmittedToBank()));
        license.setMortgageCompletedTime("COMPLETED".equals(status) ? LocalDateTime.now() : null);
        license.setLicenseStatus("COMPLETED".equals(status) ? "MORTGAGE_COMPLETED" : "MORTGAGE_PROCESSING");
        updateLicense(license, previousStatus);
        String eventContent = "COMPLETED".equals(status) ? "抵押办理已完成，绿本已提交银行" : "开始办理车辆抵押";
        appendEvent(license.getId(), "MORTGAGE_UPDATE", previousStatus, license.getLicenseStatus(),
            eventContent + appendRemark(dto.getRemark()));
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
        return objectStorageService.createPresignedPreviewUrl(objectStorageProperties.getPrivateBucket(), key);
    }

    @Override
    public String getPresignedDownloadUrl(Long licenseId, String objectKey) {
        String key = trimToNull(objectKey);
        CarOrderLicenseMaterial material = requireRegisteredObject(licenseId, key);
        String fileName = material == null ? key.substring(key.lastIndexOf('/') + 1) : material.getFileName();
        return objectStorageService.createPresignedDownloadUrl(objectStorageProperties.getPrivateBucket(), key, fileName);
    }

    @Override
    public String getDeliveryMaterialPreviewUrl(Long licenseId, Long materialId) {
        CarOrderLicense license = requireLicense(licenseId);
        return orderDeliveryService.previewForLicenseDepartment(license.getOrderId(), materialId);
    }

    @Override
    public String getDeliveryMaterialDownloadUrl(Long licenseId, Long materialId) {
        CarOrderLicense license = requireLicense(licenseId);
        return orderDeliveryService.downloadForLicenseDepartment(license.getOrderId(), materialId);
    }

    @Override
    public Path getObjectPreviewFile(Long licenseId, String objectKey) {
        String key = trimToNull(objectKey);
        requireRegisteredObject(licenseId, key);
        return objectStorageService.downloadPrivateObjectToTemporaryFile(objectStorageProperties.getPrivateBucket(), key);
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
            || key.equals(license.getRegistrationArchiveObjectKey())
            || key.equals(license.getFormalRegistrationCertificateObjectKey())
            || key.equals(license.getTempPlateObjectKey())
            || key.equals(license.getMortgageCertificateObjectKey());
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
        // 新流程由客户确认交车直接进入正式双证待上传；该入口只保留给历史数据，禁止继续创建办理中节点。
        throw new ServiceException("新上牌流程已取消登记受理和办理中步骤");
        /*
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
        String target = dto.getLicenseStatus().trim().toUpperCase();
        String previousStatus = license.getLicenseStatus();
        if (!PROCESSING.equals(target)) {
            throw new ServiceException("正式上牌受理只能登记为办理中状态");
        }
        if (!REVIEW_APPROVED.equals(license.getMaterialStatus()) || hasPendingMaterial(license.getId())
            || !hasAllRequiredMaterialsApproved(license.getId())) {
            throw new ServiceException("全部必需上牌资料审核通过后，才能登记正式上牌受理");
        }
        if (!Set.of("TEMP_PLATE_COMPLETED", "READY_FOR_DELIVERY").contains(previousStatus)) {
            throw new ServiceException("临牌审核放行后，才能登记正式上牌受理");
        }
        CarOrder order = orderMapper.selectById(license.getOrderId());
        if (order == null || order.getDeliveredTime() == null) {
            throw new ServiceException("车辆正式交付后才能登记正式上牌受理");
        }
        license.setAcceptanceNo(dto.getAcceptanceNo().trim());
        license.setAcceptanceVoucherObjectKey(requireObjectKey(dto.getAcceptanceVoucherObjectKey(), license.getId(), "voucher", "受理凭证"));
        license.setExpectedFinishTime(dto.getExpectedFinishTime());
        license.setLicenseStatus(PROCESSING);
        updateLicense(license, previousStatus);
        appendEvent(license.getId(), "ACCEPTANCE", previousStatus, PROCESSING,
            "已登记车管所受理号：" + license.getAcceptanceNo() + appendRemark(dto.getRemark()));
        */
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveSelection(CarOrderLicenseSelectionDTO dto) {
        // 正式车牌号改为上传双证时的可选字段，不再单独登记选号。
        throw new ServiceException("新上牌流程已取消正式选号登记步骤");
        /*
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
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
        */
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewOwnerSelection(OwnerLicenseSelectionReviewDTO dto) {
        throw new ServiceException("新上牌流程已取消车主正式选号审核步骤");
        /*
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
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
        */
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordActualFees(CarOrderLicenseActualFeeDTO dto) {
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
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
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
        String previousStatus = license.getLicenseStatus();
        if (!"FORMAL_DOC_REVIEW".equals(previousStatus)) {
            throw new ServiceException("客户上传行驶证和机动车登记证书后才能审核归档");
        }
        if (!REVIEW_APPROVED.equals(license.getDrivingLicenseReviewStatus())
            || !REVIEW_APPROVED.equals(license.getRegistrationCertificateReviewStatus())) {
            throw new ServiceException("请先分别审核通过行驶证和机动车登记证书（绿本）");
        }
        CarOrder order = orderMapper.selectById(license.getOrderId());
        if (order == null || order.getDeliveredTime() == null) {
            throw new ServiceException("车辆正式交付后才能归档行驶证和机动车登记证书（绿本）");
        }
        CarOrderInfo orderInfo = orderInfoMapper.selectById(license.getOrderId());
        if (orderInfo == null) throw new ServiceException("购车订单缺少价格快照");
        Long purchaseTaxCents = orderInfo.getConfirmedPurchaseTaxCents();
        Long licenseFeeCents = orderInfo.getConfirmedLicenseFeeCents();
        if (purchaseTaxCents == null) throw new ServiceException("请先在费用确认中登记购置税实际金额");
        if (licenseFeeCents == null) throw new ServiceException("请先在费用确认中登记上牌服务费实际金额");
        license.setDrivingLicenseNo(dto.getDrivingLicenseNo().trim());
        license.setDrivingLicenseObjectKey(requireObjectKey(dto.getDrivingLicenseObjectKey(), license.getId(), "archive", "行驶证"));
        license.setRegistrationArchiveObjectKey(requireObjectKey(dto.getRegistrationArchiveObjectKey(), license.getId(), "archive", "车辆备案资料"));
        license.setFormalRegistrationCertificateObjectKey(license.getRegistrationArchiveObjectKey());
        String formalPlateNo = normalizeOptionalPlateNo(dto.getFormalPlateNo());
        if (formalPlateNo != null) license.setPlateNo(formalPlateNo);
        if (Objects.equals(license.getDrivingLicenseObjectKey(), license.getRegistrationArchiveObjectKey())) {
            throw new ServiceException("行驶证与车辆备案资料不能使用同一份文件");
        }
        license.setArchiveTime(LocalDateTime.now());
        boolean loanOrder = PaymentType.LOAN.equals(order.getPaymentType());
        license.setMortgageStatus(loanOrder ? "PENDING" : null);
        license.setLicenseStatus(loanOrder ? "MORTGAGE_PENDING" : "FORMAL_DOC_COMPLETED");
        updateLicense(license, previousStatus);
        // 后台订单页可能已经登记过实际费用。归档请求未携带费用时直接复用快照，
        // 避免重复写入把车主已确认的费用状态重新改为“待确认”。
        appendEvent(license.getId(), "FORMAL_DOC_REVIEW", previousStatus, license.getLicenseStatus(),
            loanOrder ? "行驶证及绿本已归档，自动进入待抵押" : "行驶证及绿本已归档");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(Long id) {
        CarOrderLicense license = requireMutableLicense(id);
        String previousStatus = license.getLicenseStatus();
        if (!(ARCHIVED.equals(license.getLicenseStatus()) || "FORMAL_DOC_COMPLETED".equals(license.getLicenseStatus())
            || "MORTGAGE_COMPLETED".equals(license.getLicenseStatus()))
            || StringUtils.isEmpty(license.getDrivingLicenseObjectKey())
            || StringUtils.isEmpty(license.getRegistrationArchiveObjectKey())
            || StringUtils.isEmpty(license.getFormalRegistrationCertificateObjectKey())) {
            throw new ServiceException("请完成行驶证和机动车登记证书归档后再完成牌证");
        }
        CarOrder order = orderMapper.selectById(license.getOrderId());
        if (order == null || order.getDeliveredTime() == null) {
            throw new ServiceException("车辆尚未完成正式交付，不能最终归档");
        }
        if (orderInfoMapper.selectById(license.getOrderId()) == null) {
            throw new ServiceException("购车订单缺少流程快照");
        }
        if (PaymentType.LOAN.equals(order.getPaymentType())
            && !("COMPLETED".equals(license.getMortgageStatus()) && Boolean.TRUE.equals(license.getGreenBookSubmittedToBank()))) {
            throw new ServiceException("贷款订单必须完成抵押并确认绿本已交银行后才能归档");
        }
        license.setLicenseStatus(COMPLETED);
        license.setCompletedTime(LocalDateTime.now());
        updateLicense(license, previousStatus);
        appendEvent(license.getId(), "COMPLETE", previousStatus, COMPLETED, "车辆牌证及抵押流程完成，订单最终归档");
        java.util.Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("orderId", license.getOrderId());
        payload.put("licenseId", license.getId());
        payload.put("plateNo", license.getPlateNo());
        payload.put("completedTime", license.getCompletedTime().toString());
        outboxService.append(
            "car_order", license.getOrderId(), "LICENSE_COMPLETED",
            "LICENSE_COMPLETED:" + license.getOrderId(),
            payload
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
        CarOrder order = orderMapper.selectById(license.getOrderId());
        boolean freeCarStaffAccess = order != null && PaymentType.FREE_CAR.equals(order.getPaymentType())
            && SecurityUtils.getLoginUser() != null && SecurityUtils.hasPermi("dist:car-order-license:query");
        if (!SecurityUtils.isAdmin() && !Objects.equals(license.getHandlerSysUserId(), SecurityUtils.getUserId())
            && !freeCarStaffAccess) {
            throw new ServiceException("无权访问非本人经办的牌证工单");
        }
        assertVehiclePurchaseOrder(license.getOrderId());
        return license;
    }

    private CarOrderLicense requireMutableLicense(Long id) {
        CarOrderLicense license = requireLicense(id);
        assertOrderNotCanceled(orderMapper.selectById(license.getOrderId()));
        return license;
    }

    private CarOrderLicense requireMutableInvoiceLicense(Long id) {
        CarOrderLicense license = requireInvoiceLicense(id);
        assertOrderNotCanceled(orderMapper.selectById(license.getOrderId()));
        return license;
    }

    private void assertOrderNotCanceled(CarOrder order) {
        if (order != null && CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("订单已取消，只能查看，不能继续操作");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectFormalDocuments(CarOrderLicenseFormalDocRejectDTO dto) {
        CarOrderLicenseFormalDocReviewDTO review = new CarOrderLicenseFormalDocReviewDTO();
        review.setLicenseId(dto.getLicenseId());
        review.setDocumentType(dto.getDocumentType());
        review.setReviewStatus(REVIEW_REJECTED);
        review.setReviewRemark(dto.getReviewRemark());
        reviewFormalDocument(review);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewFormalDocument(CarOrderLicenseFormalDocReviewDTO dto) {
        CarOrderLicense license = requireMutableLicense(dto.getLicenseId());
        String previousStatus = license.getLicenseStatus();
        if (!Set.of("FORMAL_DOC_REVIEW", "FORMAL_DOC_REJECTED").contains(previousStatus)) {
            throw new ServiceException("当前状态不能审核正式双证");
        }
        String documentType = dto.getDocumentType() == null ? "" : dto.getDocumentType().trim().toUpperCase();
        boolean driving = "DRIVING_LICENSE".equals(documentType);
        boolean registration = "REGISTRATION_CERTIFICATE".equals(documentType)
            || "REGISTRATION_ARCHIVE".equals(documentType);
        if (!driving && !registration) throw new ServiceException("正式资料类型只能为行驶证或机动车登记证书");
        String reviewStatus = dto.getReviewStatus() == null ? "" : dto.getReviewStatus().trim().toUpperCase();
        if (!Set.of(REVIEW_APPROVED, REVIEW_REJECTED).contains(reviewStatus)) {
            throw new ServiceException("审核结果只能为通过或驳回");
        }
        String objectKey = driving ? license.getDrivingLicenseObjectKey()
            : (license.getFormalRegistrationCertificateObjectKey() != null
                ? license.getFormalRegistrationCertificateObjectKey() : license.getRegistrationArchiveObjectKey());
        if (StringUtils.isEmpty(objectKey)) throw new ServiceException("该正式资料尚未上传");
        String currentReviewStatus = driving ? license.getDrivingLicenseReviewStatus()
            : license.getRegistrationCertificateReviewStatus();
        if (!REVIEW_PENDING.equals(currentReviewStatus)) {
            throw new ServiceException("该资料已完成审核，重新上传后才能再次审核");
        }
        String remark = dto.getReviewRemark() == null ? "" : dto.getReviewRemark().trim();
        if (REVIEW_REJECTED.equals(reviewStatus) && remark.isEmpty()) {
            throw new ServiceException("驳回资料时必须填写原因");
        }
        LocalDateTime reviewedTime = LocalDateTime.now();
        String reviewer = SecurityUtils.getUsername();
        LambdaUpdateWrapper<CarOrderLicense> update = new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .eq(CarOrderLicense::getLicenseStatus, previousStatus);
        if (driving) {
            update.eq(CarOrderLicense::getDrivingLicenseReviewStatus, REVIEW_PENDING)
                .set(CarOrderLicense::getDrivingLicenseReviewStatus, reviewStatus)
                .set(CarOrderLicense::getDrivingLicenseReviewRemark, REVIEW_REJECTED.equals(reviewStatus) ? remark : null)
                .set(CarOrderLicense::getDrivingLicenseReviewedBy, reviewer)
                .set(CarOrderLicense::getDrivingLicenseReviewedTime, reviewedTime);
            license.setDrivingLicenseReviewStatus(reviewStatus);
            license.setDrivingLicenseReviewRemark(REVIEW_REJECTED.equals(reviewStatus) ? remark : null);
            license.setDrivingLicenseReviewedBy(reviewer);
            license.setDrivingLicenseReviewedTime(reviewedTime);
        } else {
            update.eq(CarOrderLicense::getRegistrationCertificateReviewStatus, REVIEW_PENDING)
                .set(CarOrderLicense::getRegistrationCertificateReviewStatus, reviewStatus)
                .set(CarOrderLicense::getRegistrationCertificateReviewRemark, REVIEW_REJECTED.equals(reviewStatus) ? remark : null)
                .set(CarOrderLicense::getRegistrationCertificateReviewedBy, reviewer)
                .set(CarOrderLicense::getRegistrationCertificateReviewedTime, reviewedTime);
            license.setRegistrationCertificateReviewStatus(reviewStatus);
            license.setRegistrationCertificateReviewRemark(REVIEW_REJECTED.equals(reviewStatus) ? remark : null);
            license.setRegistrationCertificateReviewedBy(reviewer);
            license.setRegistrationCertificateReviewedTime(reviewedTime);
        }
        if (REVIEW_REJECTED.equals(reviewStatus)) {
            update.set(CarOrderLicense::getLicenseStatus, "FORMAL_DOC_REJECTED")
                .set(CarOrderLicense::getMaterialRemark, remark);
            license.setLicenseStatus("FORMAL_DOC_REJECTED");
            license.setMaterialRemark(remark);
        }
        if (licenseMapper.update(null, update) != 1) {
            throw new ServiceException("资料审核状态已变化，请刷新后重试");
        }
        String documentName = driving ? "行驶证" : "机动车登记证书（绿本）";
        appendEvent(license.getId(), "FORMAL_DOC_REVIEW", previousStatus, license.getLicenseStatus(),
            documentName + (REVIEW_APPROVED.equals(reviewStatus) ? "审核通过" : "审核驳回：" + remark));
        if (REVIEW_REJECTED.equals(reviewStatus)) {
            CarOrder order = orderMapper.selectById(license.getOrderId());
            Long ownerUserId = order == null ? null : (order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId());
            if (ownerUserId != null) {
                Integer reviewRound = license.getFormalDocumentReviewRound() == null ? 0 : license.getFormalDocumentReviewRound();
                String outId = "LICENSE_FORMAL_DOC_REJECTED:" + license.getId() + ":" + documentType + ":" + reviewRound;
                // 只冻结驳回事实参数，投递时按当前“正式双证驳回”场景模板渲染。
                // outId 仍由资料、类型和审核轮次组成，同一轮审核重试不会重复生成站内信。
                outboxService.appendPersonalSceneTemplatePublish("car_order_license", license.getId(),
                    "owner_license_formal_doc_rejected", ownerUserId, outId,
                    Map.of("documentName", documentName,
                        "reviewRemark", StringUtils.defaultIfBlank(remark, "请联系牌证专员了解详情")),
                    "LICENSE_ORDER", license.getOrderId());
            }
        }
    }

    /** 发票由金融部跨部门归档，按专属权限的数据范围校验，不继承牌证经办人权限。 */
    private CarOrderLicense requireInvoiceLicense(Long id) {
        if (id == null) throw new ServiceException("上牌工单ID不能为空");
        CarOrderLicense license = licenseMapper.selectById(id);
        if (license == null) throw new ServiceException("上牌工单不存在");
        orderService.assertAdminOrderAccessible(license.getOrderId(), PURCHASE_INVOICE_UPLOAD_PERMISSION);
        assertVehiclePurchaseOrder(license.getOrderId());
        return license;
    }

    /** 新车和二手车购车都进入统一牌证链路，以租代购等其他业务不能混入。 */
    private void assertVehiclePurchaseOrder(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null || !List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("当前订单不是车辆购车订单，不能办理牌证");
        }
    }

    private void assertPurchaseInvoiceUploadPermission() {
        if (!SecurityUtils.isAdmin() && !SecurityUtils.hasPermi(PURCHASE_INVOICE_UPLOAD_PERMISSION)) {
            throw new ServiceException("无购车发票上传权限");
        }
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

    /**
     * 临牌审核通过和强制放行最终表达的是同一个交付前置事实。统一事件按订单聚合，确保它与后续
     * VEHICLE_DELIVERED 事件严格有序，并使用放行状态组成幂等键防止重复审核或请求重放生成重复任务。
     */
    private void appendTempPlateReleasedEvent(CarOrderLicense license, String releaseType) {
        outboxService.append(
            "car_order", license.getOrderId(), "TEMP_PLATE_RELEASED_FOR_DELIVERY",
            "TEMP_PLATE_RELEASED_FOR_DELIVERY:" + license.getOrderId() + ":" + license.getLicenseStatus(),
            java.util.Map.of("orderId", license.getOrderId(), "licenseId", license.getId(),
                "releaseType", releaseType)
        );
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
            case "ENVIRONMENTAL_LIST" -> "环保清单";
            case "COMPULSORY_INSURANCE" -> "交强险凭证";
            case "COMMERCIAL_INSURANCE" -> "商业险凭证";
            case "PERSONAL_ACCIDENT_INSURANCE" -> "人身意外险凭证";
            case "IMPORT_CUSTOMS_DECLARATION" -> "进口报关单";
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
            .replace("ENVIRONMENTAL_LIST", "环保清单")
            .replace("COMPULSORY_INSURANCE", "交强险凭证")
            .replace("COMMERCIAL_INSURANCE", "商业险凭证")
            .replace("PERSONAL_ACCIDENT_INSURANCE", "人身意外险凭证")
            .replace("IMPORT_CUSTOMS_DECLARATION", "进口报关单")
            .replace(OWNER_SELECTION_VOUCHER, "自主选号凭证");
    }

    private CarOrderLicenseMaterialVO toMaterialVo(CarOrderLicenseMaterial source) {
        CarOrderLicenseMaterialVO target = new CarOrderLicenseMaterialVO();
        BeanUtils.copyTo(source, target);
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
        BeanUtils.copyTo(source, target);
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

    private String normalizeOptionalPlateNo(String value) {
        String plateNo = trimToNull(value);
        if (plateNo == null) return null;
        plateNo = plateNo.toUpperCase();
        if (!plateNo.matches("^[\\u4e00-\\u9fa5][A-Z][A-Z0-9]{5,6}$")) {
            throw new ServiceException("请输入正确的车牌号");
        }
        return plateNo;
    }

    private String appendRemark(String remark) {
        String normalized = trimToNull(remark);
        return normalized == null ? "" : "；" + normalized;
    }

    private void assertOrderAccessible(CarOrder order) {
        if (!SecurityUtils.isAdmin() && !Objects.equals(order.getHandlerSysUserId(), SecurityUtils.getUserId())) {
            throw new ServiceException("无权从当前订单创建牌证工单");
        }
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("当前订单不是车辆购车订单，不能创建牌证工单");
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
