package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderDelivery;
import com.ruoyi.server.entity.domain.CarOrderDeliveryMaterial;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.CarOrderLicenseEvent;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.OrderDeliveryDraftDTO;
import com.ruoyi.server.entity.vo.OrderDeliveryMaterialVO;
import com.ruoyi.server.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.server.entity.vo.OrderDeliveryVO;
import com.ruoyi.server.enums.CarOrderCurrentStep;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarOrderDeliveryMapper;
import com.ruoyi.server.mapper.CarOrderDeliveryMaterialMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.CarOrderLicenseEventMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * 车辆交付资料与客户确认的统一业务入口。
 *
 * <p>后台和门店 App 只负责提交交车事实，客户确认后才委托订单服务执行正式交付收口。
 * 所有资料均存入私有对象存储，读取和删除必须先经过订单归属校验，不能把对象键当成授权凭据。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderDeliveryService {

    public static final String DRAFT = "DRAFT";
    public static final String PENDING_OWNER_CONFIRMATION = "PENDING_OWNER_CONFIRMATION";
    public static final String OWNER_REJECTED = "OWNER_REJECTED";
    public static final String OWNER_CONFIRMED = "OWNER_CONFIRMED";
    private static final Set<String> MATERIAL_TYPES = Set.of("PHOTO", "VIDEO", "CONFIRMATION", "CUSTOM");

    private final CarOrderDeliveryMapper deliveryMapper;
    private final CarOrderDeliveryMaterialMapper materialMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarOrderLicenseMapper licenseMapper;
    private final CarOrderLicenseEventMapper licenseEventMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final IDistUserService distUserService;
    private final IDistStoreEmploymentService storeEmploymentService;
    private final IOrderService orderService;
    private final IDistDepartmentTaskService departmentTaskService;
    private final CarOrderFlowLogService flowLogService;
    private final IBusinessOutboxService outboxService;
    private final ObjectStorageService objectStorageService;

    public OrderDeliveryVO getForAdmin(Long orderId) {
        assertAdminNewCarOrderAccessible(orderId, "order:query");
        // 当前草稿的可编辑事实必须由服务端给出，前端不能仅凭状态自行推断权限。
        return toView(loadLatest(orderId), true, true, false);
    }

    /** 牌证工单只读投影，权限和数据范围使用牌证查询权限计算，不能继承订单编辑能力。 */
    public OrderDeliveryVO getForLicenseDepartment(Long orderId) {
        assertAdminNewCarOrderAccessible(orderId, "dist:car-order-license:query");
        return toView(loadLatest(orderId), false, false, false);
    }

    public OrderDeliveryVO getForStore(Long storeUserId, Long orderId) {
        assertStoreOrder(storeUserId, orderId);
        CarOrder order = orderMapper.selectById(orderId);
        boolean stageReady = !isStagedPurchaseOrder(order) || "ready_for_delivery".equals(order.getPurchaseStage());
        CarOrderDelivery latest = loadLatest(orderId);
        if (latest == null) {
            // 首次登记尚未产生草稿时也返回服务端权限事实，避免门店端因另一个订单详情请求失败
            // 把“待交车可登记”误判成只读，从而隐藏工作人员选择和上传入口。
            OrderDeliveryVO empty = new OrderDeliveryVO();
            empty.setCanEdit(stageReady);
            empty.setCanSubmit(stageReady);
            empty.setCanCreateRectification(false);
            empty.setCanOwnerConfirm(false);
            empty.setMaterials(List.of());
            empty.setHistory(List.of());
            return empty;
        }
        return toView(latest, stageReady, stageReady, false);
    }

    /**
     * 返回本订单门店当前有效员工和门店店主。该列表与保存草稿时的身份校验使用同一数据源，
     * 以免门店端能选择到最终无法提交的人员。
     */
    public List<OrderDeliveryEmployeeOptionVO> listDeliveryEmployeeOptionsForStore(Long storeUserId, Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertStoreOrder(storeUserId, orderId);
        LinkedHashSet<Long> employeeIds = effectiveStoreEmployeeIds(order.getStoreId());
        // 门店店主同样可以实际交车；只允许启用且绑定当前订单门店的门店账号进入候选项。
        distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getStoreId, order.getStoreId())
            .eq(DistUser::getRoleType, DistUserRoleType.STORE))
            .stream().filter(user -> !Boolean.TRUE.equals(user.getStatus()))
            .map(DistUser::getId).filter(Objects::nonNull).forEach(employeeIds::add);
        if (employeeIds.isEmpty()) {
            return List.of();
        }
        return distUserService.listByIds(employeeIds).stream()
            .filter(Objects::nonNull)
            .filter(employee -> isEligibleStoreDeliveryPerson(employee.getId(), order.getStoreId()))
            .map(employee -> new OrderDeliveryEmployeeOptionVO(employee.getId(),
                hasText(employee.getRealName()) ? employee.getRealName() : employee.getUsername(),
                employee.getRoleType() == DistUserRoleType.STORE ? "门店店主" : "门店员工"))
            .sorted(Comparator.comparing(OrderDeliveryEmployeeOptionVO::getName,
                Comparator.nullsLast(String::compareTo)))
            .toList();
    }

    public OrderDeliveryVO getForOwner(Long ownerUserId, Long orderId) {
        assertOwnerOrder(ownerUserId, orderId);
        CarOrderDelivery delivery = loadLatest(orderId);
        return toView(delivery, false, false,
            delivery != null && PENDING_OWNER_CONFIRMATION.equals(delivery.getStatus()));
    }

    @Transactional(rollbackFor = Exception.class)
    public OrderDeliveryVO saveAdminDraft(Long orderId, OrderDeliveryDraftDTO dto) {
        assertAdminNewCarOrderAccessible(orderId, "order:edit");
        return saveDraft(orderId, dto, "ADMIN", SecurityUtils.getUserId(), SecurityUtils.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public OrderDeliveryVO saveStoreDraft(Long storeUserId, Long orderId, OrderDeliveryDraftDTO dto) {
        DistUser storeUser = assertStoreOrder(storeUserId, orderId);
        return saveDraft(orderId, dto, "STORE", storeUser.getId(), storeUser.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public OrderDeliveryVO createAdminRectificationDraft(Long orderId) {
        assertAdminNewCarOrderAccessible(orderId, "order:edit");
        return createRectificationDraft(orderId, SecurityUtils.getUserId(), SecurityUtils.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public OrderDeliveryVO createStoreRectificationDraft(Long storeUserId, Long orderId) {
        DistUser storeUser = assertStoreOrder(storeUserId, orderId);
        return createRectificationDraft(orderId, storeUser.getId(), storeUser.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public OrderDeliveryMaterialVO uploadAdminMaterial(Long orderId, String materialType, String materialName,
                                                        MultipartFile file) {
        assertAdminNewCarOrderAccessible(orderId, "order:edit");
        return uploadMaterial(orderId, materialType, materialName, file, SecurityUtils.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public OrderDeliveryMaterialVO uploadStoreMaterial(Long storeUserId, Long orderId, String materialType,
                                                        String materialName, MultipartFile file) {
        DistUser storeUser = assertStoreOrder(storeUserId, orderId);
        return uploadMaterial(orderId, materialType, materialName, file, storeUser.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteAdminMaterial(Long orderId, Long materialId) {
        assertAdminNewCarOrderAccessible(orderId, "order:edit");
        deleteMaterial(orderId, materialId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteStoreMaterial(Long storeUserId, Long orderId, Long materialId) {
        assertStoreOrder(storeUserId, orderId);
        deleteMaterial(orderId, materialId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void submitAdmin(Long orderId) {
        assertAdminNewCarOrderAccessible(orderId, "order:edit");
        submit(orderId, "ADMIN", SecurityUtils.getUserId(), SecurityUtils.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public void submitStore(Long storeUserId, Long orderId) {
        DistUser storeUser = assertStoreOrder(storeUserId, orderId);
        submit(orderId, "STORE", storeUser.getId(), storeUser.getUsername());
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmByOwner(Long ownerUserId, Long orderId) {
        CarOrder order = assertOwnerOrder(ownerUserId, orderId);
        CarOrderDelivery delivery = lockLatest(orderId);
        if (delivery == null || !PENDING_OWNER_CONFIRMATION.equals(delivery.getStatus())) {
            throw new ServiceException("当前没有待确认的交车资料");
        }
        LocalDateTime confirmedTime = LocalDateTime.now();
        if (deliveryMapper.update(null, new LambdaUpdateWrapper<CarOrderDelivery>()
            .eq(CarOrderDelivery::getId, delivery.getId())
            .eq(CarOrderDelivery::getStatus, PENDING_OWNER_CONFIRMATION)
            .set(CarOrderDelivery::getStatus, OWNER_CONFIRMED)
            .set(CarOrderDelivery::getCustomerConfirmed, true)
            .set(CarOrderDelivery::getCustomerConfirmedTime, confirmedTime)) != 1) {
            throw new ServiceException("交车确认状态已变化，请刷新后重试");
        }
        // 正式交付收口严格在客户确认之后执行，提交时间不能替代客户确认事实。
        orderService.completeDeliveryAfterOwnerConfirmation(order.getId(), delivery.getDeliveredTime(),
            delivery.getDeliveryEmployeeUserId());
        // 客户确认后不再创建后台受理/选号节点，直接等待车主自行办理并上传正式双证。
        openFormalDocumentsAfterOwnerConfirmation(orderId, confirmedTime);
        departmentTaskService.openLicenseAfterOwnerConfirmation(orderId);
        flowLogService.recordStep(orderId, CarOrderCurrentStep.CAR_DELIVERED, CarOrderStatus.COMPLETED,
            delivery.getDeliveredTime(), ownerUserId, ownerName(ownerUserId), "客户确认已顺利提车");
    }

    private void openFormalDocumentsAfterOwnerConfirmation(Long orderId, LocalDateTime confirmedTime) {
        CarOrderLicense license = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId).last("limit 1"));
        if (license == null || Set.of("FORMAL_DOC_PENDING", "FORMAL_DOC_REVIEW", "FORMAL_DOC_COMPLETED",
            "MORTGAGE_PENDING", "MORTGAGE_PROCESSING", "MORTGAGE_COMPLETED", "COMPLETED")
            .contains(license.getLicenseStatus())) {
            return;
        }
        String previous = license.getLicenseStatus();
        if (!Set.of("TEMP_PLATE_COMPLETED", "READY_FOR_DELIVERY", "PROCESSING", "SELECTED", "ARCHIVED")
            .contains(previous)) {
            throw new ServiceException("临牌尚未审核放行，不能进入正式双证上传阶段");
        }
        if (licenseMapper.update(null, new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .eq(CarOrderLicense::getLicenseStatus, previous)
            .set(CarOrderLicense::getLicenseStatus, "FORMAL_DOC_PENDING")) != 1) {
            throw new ServiceException("牌证工单状态已变化，请刷新后重试");
        }
        CarOrderLicenseEvent event = new CarOrderLicenseEvent();
        event.setLicenseId(license.getId());
        event.setEventType("FORMAL_DOCUMENTS_REQUESTED");
        event.setFromStatus(previous);
        event.setToStatus("FORMAL_DOC_PENDING");
        event.setEventContent("客户已确认交车，请自行办理正式车牌并上传行驶证和机动车登记证书");
        event.setOperatorName("系统");
        event.setCreateBy("system");
        licenseEventMapper.insert(event);
    }

    @Transactional(rollbackFor = Exception.class)
    public void rejectByOwner(Long ownerUserId, Long orderId, String reason) {
        assertOwnerOrder(ownerUserId, orderId);
        String normalized = normalizeRequired(reason, "交车问题说明", 500);
        CarOrderDelivery delivery = lockLatest(orderId);
        if (delivery == null || !PENDING_OWNER_CONFIRMATION.equals(delivery.getStatus())) {
            throw new ServiceException("当前没有待确认的交车资料");
        }
        if (deliveryMapper.update(null, new LambdaUpdateWrapper<CarOrderDelivery>()
            .eq(CarOrderDelivery::getId, delivery.getId())
            .eq(CarOrderDelivery::getStatus, PENDING_OWNER_CONFIRMATION)
            .set(CarOrderDelivery::getStatus, OWNER_REJECTED)
            .set(CarOrderDelivery::getRejectedReason, normalized)
            .set(CarOrderDelivery::getRejectedTime, LocalDateTime.now())) != 1) {
            throw new ServiceException("交车确认状态已变化，请刷新后重试");
        }
        // 退回只改变交车资料工作流，订单仍处于处理中；阶段退回待交车，正式交付事实保持为空。
        orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getPurchaseStage, "ready_for_delivery"));
        departmentTaskService.reopenDeliveryAfterOwnerRejected(orderId, delivery.getRevisionNo());
        flowLogService.recordStep(orderId, CarOrderCurrentStep.CAR_DELIVERED, CarOrderStatus.PROCESSING,
            LocalDateTime.now(), ownerUserId, ownerName(ownerUserId), "客户退回交车资料：" + normalized);
        outboxService.append("car_order", orderId, "DELIVERY_REJECTED_BY_OWNER",
            "DELIVERY_REJECTED_BY_OWNER:" + orderId + ":" + delivery.getRevisionNo(),
            java.util.Map.of("orderId", orderId, "revisionNo", delivery.getRevisionNo(), "ownerUserId", ownerUserId));
    }

    public String previewForAdmin(Long orderId, Long materialId) {
        assertAdminNewCarOrderAccessible(orderId, "order:query");
        return preview(orderId, materialId);
    }

    public String previewForLicenseDepartment(Long orderId, Long materialId) {
        assertAdminNewCarOrderAccessible(orderId, "dist:car-order-license:query");
        return preview(orderId, materialId);
    }

    public String downloadForLicenseDepartment(Long orderId, Long materialId) {
        assertAdminNewCarOrderAccessible(orderId, "dist:car-order-license:query");
        CarOrderDeliveryMaterial material = requireMaterial(orderId, materialId);
        return objectStorageService.createPresignedDownloadUrl(null, material.getObjectKey(), material.getFileName());
    }

    public String previewForStore(Long storeUserId, Long orderId, Long materialId) {
        assertStoreOrder(storeUserId, orderId);
        return preview(orderId, materialId);
    }

    public String previewForOwner(Long ownerUserId, Long orderId, Long materialId) {
        assertOwnerOrder(ownerUserId, orderId);
        return preview(orderId, materialId);
    }

    private OrderDeliveryVO saveDraft(Long orderId, OrderDeliveryDraftDTO dto, String actorType, Long actorId,
                                      String actorName) {
        CarOrder order = lockOrder(orderId);
        validateOrderCanPrepare(order);
        validateDraft(dto, order);
        CarOrderDelivery current = lockLatest(orderId);
        CarOrderDelivery draft;
        if (current == null) {
            draft = newDelivery(order, 1, actorName);
            insertDelivery(draft);
        } else if (OWNER_REJECTED.equals(current.getStatus())) {
            // 整改不能覆盖被客户退回的证据。新轮次复制资料，随后只编辑新草稿。
            draft = newDelivery(order, current.getRevisionNo() + 1, actorName);
            insertDelivery(draft);
            copyMaterials(current.getId(), draft.getId(), actorName);
        } else if (DRAFT.equals(current.getStatus())) {
            draft = current;
        } else {
            throw new ServiceException("交车资料已提交客户确认，暂不能修改");
        }
        draft.setDeliveredTime(dto.getDeliveredTime());
        draft.setDeliveryEmployeeUserId(dto.getDeliveryEmployeeUserId());
        draft.setSubmittedActorType(actorType);
        draft.setSubmittedActorId(actorId);
        draft.setUpdateBy(actorName);
        if (deliveryMapper.updateById(draft) != 1) {
            throw new ServiceException("保存交车资料失败");
        }
        departmentTaskService.markDeliveryDraft(orderId);
        return toView(draft, true, true, false);
    }

    /**
     * 将客户退回的证据版本复制为新的可编辑草稿。显式创建能让三端在进入编辑页之前就看到一致的
     * revisionNo、权限事实和资料列表，也避免把“保存基础信息”同时当成隐式换版本操作。
     */
    private OrderDeliveryVO createRectificationDraft(Long orderId, Long actorId, String actorName) {
        CarOrder order = lockOrder(orderId);
        validateOrderCanPrepare(order);
        CarOrderDelivery current = lockLatest(orderId);
        if (current == null) {
            throw new ServiceException("当前没有被客户退回的交车资料");
        }
        // 同一按钮因网络重试被再次调用时，直接返回已经创建的整改草稿，不重复增加轮次。
        if (DRAFT.equals(current.getStatus()) && current.getRevisionNo() != null && current.getRevisionNo() > 1) {
            departmentTaskService.markDeliveryDraft(orderId);
            return toView(current, true, true, false);
        }
        if (!OWNER_REJECTED.equals(current.getStatus())) {
            throw new ServiceException("当前交车资料不需要创建整改版本");
        }
        CarOrderDelivery draft = newDelivery(order, current.getRevisionNo() + 1, actorName);
        draft.setDeliveredTime(current.getDeliveredTime());
        draft.setDeliveryEmployeeUserId(current.getDeliveryEmployeeUserId());
        insertDelivery(draft);
        copyMaterials(current.getId(), draft.getId(), actorName);
        departmentTaskService.markDeliveryDraft(orderId);
        flowLogService.recordStep(orderId, CarOrderCurrentStep.CAR_DELIVERED, CarOrderStatus.PROCESSING,
            LocalDateTime.now(), actorId, actorName,
            "已创建第" + draft.getRevisionNo() + "轮交车整改草稿，等待补充后重新提交");
        return toView(draft, true, true, false);
    }

    private OrderDeliveryMaterialVO uploadMaterial(Long orderId, String materialType, String materialName,
                                                    MultipartFile file, String actorName) {
        // 上传也必须重复执行交车前置条件校验，避免通过绕过“保存草稿”的调用顺序在未到待交车阶段写入资料。
        validateOrderCanPrepare(lockOrder(orderId));
        CarOrderDelivery delivery = lockLatest(orderId);
        if (delivery == null || !DRAFT.equals(delivery.getStatus())) {
            throw new ServiceException("请先保存交车工作人员和实际交车时间，再上传资料");
        }
        String type = normalizeMaterialType(materialType);
        validateFile(type, materialName, file);
        long count = materialMapper.selectCount(new LambdaQueryWrapper<CarOrderDeliveryMaterial>()
            .eq(CarOrderDeliveryMaterial::getDeliveryId, delivery.getId())
            .eq(CarOrderDeliveryMaterial::getMaterialType, type));
        int limit = materialLimit(type);
        if (count >= limit) {
            throw new ServiceException(materialLabel(type) + "最多上传" + limit + "份");
        }
        ObjectStorageUploadVo uploaded = objectStorageService.upload(file,
            "order-delivery/" + orderId + "/revision-" + delivery.getRevisionNo() + "/" + type.toLowerCase(Locale.ROOT),
            ObjectStorageAccessPolicy.PRIVATE);
        CarOrderDeliveryMaterial material = new CarOrderDeliveryMaterial();
        material.setDeliveryId(delivery.getId());
        material.setMaterialType(type);
        material.setMaterialName("CUSTOM".equals(type) ? normalizeRequired(materialName, "自定义资料名称", 50) : materialLabel(type));
        material.setFileName(uploaded.getOriginalFilename());
        material.setObjectKey(uploaded.getObjectKey());
        material.setContentType(uploaded.getContentType());
        material.setFileSize(uploaded.getSize());
        material.setSortOrder((int) count + 1);
        material.setVisibleToCustomer(true);
        material.setCreateBy(actorName);
        if (materialMapper.insert(material) != 1) {
            throw new ServiceException("保存交车资料失败");
        }
        return toMaterialView(material);
    }

    private void deleteMaterial(Long orderId, Long materialId) {
        CarOrderDeliveryMaterial material = materialMapper.selectById(materialId);
        if (material == null) throw new ServiceException("交车资料不存在");
        CarOrderDelivery delivery = deliveryMapper.selectById(material.getDeliveryId());
        if (delivery == null || !Objects.equals(delivery.getOrderId(), orderId) || !DRAFT.equals(delivery.getStatus())) {
            throw new ServiceException("当前交车资料不可删除");
        }
        if (materialMapper.deleteById(materialId) != 1) throw new ServiceException("删除交车资料失败");
        // 历史版本可复用同一私有文件，只有完全没有引用时才删除对象，避免破坏审计快照。
        if (materialMapper.selectCount(new LambdaQueryWrapper<CarOrderDeliveryMaterial>()
            .eq(CarOrderDeliveryMaterial::getObjectKey, material.getObjectKey())) == 0) {
            objectStorageService.delete(null, material.getObjectKey());
        }
    }

    private void submit(Long orderId, String actorType, Long actorId, String actorName) {
        CarOrder order = lockOrder(orderId);
        validateOrderCanPrepare(order);
        CarOrderDelivery draft = lockLatest(orderId);
        if (draft == null || !DRAFT.equals(draft.getStatus())) {
            throw new ServiceException("当前没有可提交的交车资料");
        }
        if (draft.getDeliveryEmployeeUserId() == null || draft.getDeliveredTime() == null) {
            throw new ServiceException("请先填写交车工作人员和实际交车时间");
        }
        long photoCount = materialMapper.selectCount(new LambdaQueryWrapper<CarOrderDeliveryMaterial>()
            .eq(CarOrderDeliveryMaterial::getDeliveryId, draft.getId())
            .eq(CarOrderDeliveryMaterial::getMaterialType, "PHOTO"));
        long confirmationCount = materialMapper.selectCount(new LambdaQueryWrapper<CarOrderDeliveryMaterial>()
            .eq(CarOrderDeliveryMaterial::getDeliveryId, draft.getId())
            .eq(CarOrderDeliveryMaterial::getMaterialType, "CONFIRMATION"));
        if (photoCount < 1L || confirmationCount < 1L) {
            throw new ServiceException("提交交车确认至少需要1张提车照片和1份交车确认书");
        }
        LocalDateTime submittedTime = LocalDateTime.now();
        if (deliveryMapper.update(null, new LambdaUpdateWrapper<CarOrderDelivery>()
            .eq(CarOrderDelivery::getId, draft.getId())
            .eq(CarOrderDelivery::getStatus, DRAFT)
            .set(CarOrderDelivery::getStatus, PENDING_OWNER_CONFIRMATION)
            .set(CarOrderDelivery::getSubmittedTime, submittedTime)
            .set(CarOrderDelivery::getSubmittedActorType, actorType)
            .set(CarOrderDelivery::getSubmittedActorId, actorId)
            .set(CarOrderDelivery::getUpdateBy, actorName)) != 1) {
            throw new ServiceException("交车资料已被其他操作处理，请刷新后重试");
        }
        orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getPurchaseStage, "awaiting_owner_delivery_confirmation"));
        departmentTaskService.waitForOwnerConfirmation(orderId, draft.getRevisionNo());
        flowLogService.recordStep(orderId, CarOrderCurrentStep.CAR_DELIVERED, CarOrderStatus.PROCESSING,
            submittedTime, actorId, actorName, "门店已提交交车资料，等待客户确认提车（第" + draft.getRevisionNo() + "轮）");
        outboxService.append("car_order", orderId, "DELIVERY_SUBMITTED_FOR_OWNER_CONFIRMATION",
            "DELIVERY_SUBMITTED_FOR_OWNER_CONFIRMATION:" + orderId + ":" + draft.getRevisionNo(),
            java.util.Map.of("orderId", orderId, "revisionNo", draft.getRevisionNo()));
    }

    private void validateOrderCanPrepare(CarOrder order) {
        if (order == null) throw new ServiceException("订单不存在");
        if (order.getDeliveredTime() != null) throw new ServiceException("订单已正式交付，不能修改交车资料");
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同尚未签署，不能登记交车资料");
        }
        boolean stagedPurchaseOrder = isStagedPurchaseOrder(order);
        LocalDateTime paidTime = stagedPurchaseOrder
            ? order.getFinalPaymentPaidTime() : order.getOrderPaidTime();
        if (paidTime == null) {
            throw new ServiceException(stagedPurchaseOrder
                ? "订单尾款或首付差额尚未支付，不能登记交车资料"
                : "订单尚未完成付款，不能登记交车资料");
        }
        if (order.getOrderStatus() == CarOrderStatus.CANCELED) {
            throw new ServiceException("订单已取消，不能登记交车资料");
        }
        if (order.getOrderStatus() != CarOrderStatus.PROCESSING) {
            throw new ServiceException("订单尚未进入办理中状态，不能登记交车资料");
        }
        // 分阶段订单只有在尾款/首付差额、后台前置流程和临牌放行全部完成后才进入该阶段。
        // 旧版整单支付订单没有可靠的 purchaseStage，继续沿用下方事实校验保持兼容。
        if (isStagedPurchaseOrder(order) && !"ready_for_delivery".equals(order.getPurchaseStage())) {
            throw new ServiceException("订单尚未进入待交车阶段，不能登记交车资料");
        }
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        if (info == null || info.getVehicleId() == null) throw new ServiceException("订单尚未关联实车，不能登记交车资料");
        if (!PurchaseFeeFinalizationService.isFinalFeeConfirmed(info)) {
            throw new ServiceException("最终费用尚未由车主确认，不能登记交车资料");
        }
        LocalDate today = LocalDate.now();
        long effectivePolicyCount = insurancePolicyMapper.selectCount(
            new LambdaQueryWrapper<CarInsurancePolicy>()
                .eq(CarInsurancePolicy::getOrderId, order.getId())
                .eq(CarInsurancePolicy::getStatus, "effective")
                .le(CarInsurancePolicy::getEffectiveDate, today)
                .ge(CarInsurancePolicy::getExpiryDate, today));
        if (effectivePolicyCount < 1L) {
            throw new ServiceException("车辆保险尚未生效，不能登记交车资料");
        }
        CarOrderLicense license = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, order.getId()).last("limit 1"));
        boolean normalRelease = license != null
            && "APPROVED".equals(license.getTempPlateReviewStatus())
            && "TEMP_PLATE_COMPLETED".equals(license.getLicenseStatus());
        if (!normalRelease) {
            throw new ServiceException("临牌审核放行后才能提交交车资料");
        }
    }

    private void validateDraft(OrderDeliveryDraftDTO dto, CarOrder order) {
        if (dto == null || dto.getDeliveredTime() == null || dto.getDeliveryEmployeeUserId() == null) {
            throw new ServiceException("实际交车时间和交车工作人员不能为空");
        }
        LocalDateTime paidTime = isStagedPurchaseOrder(order)
            ? order.getFinalPaymentPaidTime() : order.getOrderPaidTime();
        if (paidTime == null || dto.getDeliveredTime().isBefore(paidTime) || dto.getDeliveredTime().isAfter(LocalDateTime.now())) {
            throw new ServiceException("实际交车时间必须在有效付款时间之后且不能晚于当前时间");
        }
        if (!isEligibleStoreDeliveryPerson(dto.getDeliveryEmployeeUserId(), order.getStoreId())) {
            throw new ServiceException("交车人不是该门店的有效员工或店主");
        }
    }

    /**
     * 员工下拉和保存校验共用同一数据口径。新数据使用正式任职关系，历史数据继续
     * 兼容 dist_user 上的门店员工标记，避免历史门店因尚未回填任职关系而无法登记交车。
     */
    private LinkedHashSet<Long> effectiveStoreEmployeeIds(Long storeId) {
        LinkedHashSet<Long> employeeIds = new LinkedHashSet<>(
            storeEmploymentService.listEffectiveEmployeeUserIds(storeId));
        if (storeId == null) {
            return employeeIds;
        }
        distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getStoreId, storeId)
            .eq(DistUser::getIsStoreEmployee, true)
            .and(wrapper -> wrapper.ne(DistUser::getStatus, true).or().isNull(DistUser::getStatus))
            .and(wrapper -> wrapper.ne(DistUser::getJobStatus, "left").or().isNull(DistUser::getJobStatus)))
            .stream()
            .map(DistUser::getId)
            .filter(Objects::nonNull)
            .forEach(employeeIds::add);
        return employeeIds;
    }

    private boolean isEffectiveStoreDeliveryEmployee(Long userId, Long storeId) {
        if (userId == null || storeId == null) {
            return false;
        }
        DistUser employee = distUserService.getById(userId);
        if (!isEnabledStoreAccount(employee, storeId)) {
            return false;
        }
        return storeEmploymentService.isEffectiveEmployee(userId, storeId)
            || Boolean.TRUE.equals(employee.getIsStoreEmployee());
    }

    /** 员工需有有效任职关系；店主以有效门店账号身份参与，二者都必须绑定订单所属门店。 */
    private boolean isEligibleStoreDeliveryPerson(Long userId, Long storeId) {
        if (userId == null || storeId == null) return false;
        DistUser user = distUserService.getById(userId);
        if (!isEnabledStoreAccount(user, storeId)) return false;
        return user.getRoleType() == DistUserRoleType.STORE
            || storeEmploymentService.isEffectiveEmployee(userId, storeId)
            || Boolean.TRUE.equals(user.getIsStoreEmployee());
    }

    /** 任职关系与账号状态必须同时有效，避免下拉和保存放行停用或已离职账号。 */
    private boolean isEnabledStoreAccount(DistUser employee, Long storeId) {
        return employee != null
            && Objects.equals(employee.getStoreId(), storeId)
            && !Boolean.TRUE.equals(employee.getStatus())
            && !"left".equalsIgnoreCase(employee.getJobStatus());
    }

    /**
     * 分阶段购车订单必须以尾款或首付差额到账时间作为交车付款事实；orderPaidTime 只兼容历史整单支付订单。
     */
    private boolean isStagedPurchaseOrder(CarOrder order) {
        return order != null
            && List.of("new_car", "used_car").contains(order.getOrderType())
            && (order.getDepositAmountCents() != null || hasText(order.getPurchaseStage()));
    }

    private CarOrderDelivery newDelivery(CarOrder order, int revisionNo, String actorName) {
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        CarOrderDelivery delivery = new CarOrderDelivery();
        delivery.setOrderId(order.getId());
        delivery.setVehicleId(info == null ? null : info.getVehicleId());
        delivery.setRevisionNo(revisionNo);
        delivery.setStatus(DRAFT);
        delivery.setCustomerConfirmed(false);
        delivery.setCreateBy(actorName);
        return delivery;
    }

    private void insertDelivery(CarOrderDelivery delivery) {
        if (deliveryMapper.insert(delivery) != 1) throw new ServiceException("创建交车资料草稿失败");
    }

    private void copyMaterials(Long fromDeliveryId, Long toDeliveryId, String actorName) {
        List<CarOrderDeliveryMaterial> previous = materialMapper.selectList(new LambdaQueryWrapper<CarOrderDeliveryMaterial>()
            .eq(CarOrderDeliveryMaterial::getDeliveryId, fromDeliveryId).orderByAsc(CarOrderDeliveryMaterial::getSortOrder));
        for (CarOrderDeliveryMaterial source : previous) {
            CarOrderDeliveryMaterial copy = new CarOrderDeliveryMaterial();
            copy.setDeliveryId(toDeliveryId);
            copy.setMaterialType(source.getMaterialType());
            copy.setMaterialName(source.getMaterialName());
            copy.setFileName(source.getFileName());
            copy.setObjectKey(source.getObjectKey());
            copy.setContentType(source.getContentType());
            copy.setFileSize(source.getFileSize());
            copy.setSortOrder(source.getSortOrder());
            copy.setVisibleToCustomer(source.getVisibleToCustomer());
            copy.setCreateBy(actorName);
            materialMapper.insert(copy);
        }
    }

    private CarOrderDelivery lockLatest(Long orderId) {
        return deliveryMapper.selectOne(new LambdaQueryWrapper<CarOrderDelivery>()
            .eq(CarOrderDelivery::getOrderId, orderId).orderByDesc(CarOrderDelivery::getRevisionNo).last("limit 1 for update"));
    }

    private CarOrderDelivery loadLatest(Long orderId) {
        return deliveryMapper.selectOne(new LambdaQueryWrapper<CarOrderDelivery>()
            .eq(CarOrderDelivery::getOrderId, orderId).orderByDesc(CarOrderDelivery::getRevisionNo).last("limit 1"));
    }

    private CarOrder lockOrder(Long orderId) {
        CarOrder order = orderMapper.selectByIdForUpdate(orderId);
        if (order == null) throw new ServiceException("订单不存在");
        return order;
    }

    private DistUser assertStoreOrder(Long storeUserId, Long orderId) {
        DistUser user = distUserService.getById(storeUserId);
        CarOrder order = orderMapper.selectById(orderId);
        if (user == null || user.getStoreId() == null || Boolean.TRUE.equals(user.getStatus())
            || order == null || !Objects.equals(user.getStoreId(), order.getStoreId())) {
            throw new ServiceException("无权操作当前门店订单");
        }
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("当前订单不是车辆购车订单，不能办理交车");
        }
        return user;
    }

    private CarOrder assertOwnerOrder(Long ownerUserId, Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        Long customerId = order == null ? null : (order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId());
        if (order == null || !Objects.equals(customerId, ownerUserId)) throw new ServiceException("无权操作当前订单交车确认");
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("当前订单不是车辆购车订单，不能办理交车");
        }
        return order;
    }

    /** 后台访问保留既有数据权限校验，并将交车资料限定为新车购车订单。 */
    private void assertAdminNewCarOrderAccessible(Long orderId, String permission) {
        orderService.assertAdminOrderAccessible(orderId, permission);
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("当前订单不是车辆购车订单，不能办理交车");
        }
    }

    private String preview(Long orderId, Long materialId) {
        CarOrderDeliveryMaterial material = requireMaterial(orderId, materialId);
        return objectStorageService.createPresignedPreviewUrl(null, material.getObjectKey());
    }

    /** 资料 ID 必须落在当前订单任一交付轮次内，历史轮次也允许只读查看。 */
    private CarOrderDeliveryMaterial requireMaterial(Long orderId, Long materialId) {
        CarOrderDeliveryMaterial material = materialMapper.selectById(materialId);
        if (material == null) throw new ServiceException("交车资料不存在");
        CarOrderDelivery delivery = deliveryMapper.selectById(material.getDeliveryId());
        if (delivery == null || !Objects.equals(orderId, delivery.getOrderId())) {
            throw new ServiceException("无权访问交车资料");
        }
        return material;
    }

    private OrderDeliveryVO toView(CarOrderDelivery delivery, boolean canEdit, boolean canSubmit, boolean canOwnerConfirm) {
        return toView(delivery, canEdit, canSubmit, canOwnerConfirm, true);
    }

    /** 历史版本只返回证据事实，不能继承当前访问者的编辑、提交或客户确认权限。 */
    private OrderDeliveryVO toView(CarOrderDelivery delivery, boolean canEdit, boolean canSubmit,
                                   boolean canOwnerConfirm, boolean includeHistory) {
        if (delivery == null) return null;
        OrderDeliveryVO view = new OrderDeliveryVO();
        view.setId(delivery.getId());
        view.setRevisionNo(delivery.getRevisionNo());
        view.setStatus(delivery.getStatus());
        view.setActualDeliveryTime(delivery.getDeliveredTime());
        view.setDeliveryEmployeeUserId(delivery.getDeliveryEmployeeUserId());
        view.setDeliveryEmployeeName(ownerName(delivery.getDeliveryEmployeeUserId()));
        view.setSubmittedTime(delivery.getSubmittedTime());
        view.setCustomerConfirmedTime(delivery.getCustomerConfirmedTime());
        view.setRejectedTime(delivery.getRejectedTime());
        view.setRejectedReason(delivery.getRejectedReason());
        view.setCanEdit(canEdit && DRAFT.equals(delivery.getStatus()));
        view.setCanSubmit(canSubmit && DRAFT.equals(delivery.getStatus()));
        view.setCanCreateRectification((canEdit || canSubmit) && OWNER_REJECTED.equals(delivery.getStatus()));
        view.setCanOwnerConfirm(canOwnerConfirm);
        List<OrderDeliveryMaterialVO> materials = materialMapper.selectList(new LambdaQueryWrapper<CarOrderDeliveryMaterial>()
            .eq(CarOrderDeliveryMaterial::getDeliveryId, delivery.getId()).orderByAsc(CarOrderDeliveryMaterial::getSortOrder))
            .stream().map(this::toMaterialView).toList();
        view.setMaterials(materials);
        if (includeHistory) {
            List<OrderDeliveryVO> history = deliveryMapper.selectList(new LambdaQueryWrapper<CarOrderDelivery>()
                .eq(CarOrderDelivery::getOrderId, delivery.getOrderId())
                .lt(CarOrderDelivery::getRevisionNo, delivery.getRevisionNo())
                .orderByDesc(CarOrderDelivery::getRevisionNo))
                .stream().map(item -> toView(item, false, false, false, false)).toList();
            view.setHistory(history);
        }
        return view;
    }

    private OrderDeliveryMaterialVO toMaterialView(CarOrderDeliveryMaterial source) {
        OrderDeliveryMaterialVO target = new OrderDeliveryMaterialVO();
        target.setId(source.getId());
        target.setMaterialType(source.getMaterialType());
        target.setMaterialName(source.getMaterialName());
        target.setFileName(source.getFileName());
        target.setContentType(source.getContentType());
        target.setFileSize(source.getFileSize());
        target.setSortOrder(source.getSortOrder());
        return target;
    }

    private String normalizeMaterialType(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!MATERIAL_TYPES.contains(normalized)) throw new ServiceException("交车资料类型不正确");
        return normalized;
    }

    private void validateFile(String type, String materialName, MultipartFile file) {
        if (file == null || file.isEmpty()) throw new ServiceException("请选择要上传的交车资料");
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        long maxSize = "VIDEO".equals(type) ? 100L * 1024 * 1024 : 20L * 1024 * 1024;
        if (file.getSize() > maxSize) throw new ServiceException(materialLabel(type) + "文件大小超过限制");
        boolean image = Set.of("image/jpeg", "image/png", "image/webp").contains(contentType);
        boolean document = Set.of("application/pdf", "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document").contains(contentType);
        boolean valid = switch (type) {
            case "PHOTO" -> image;
            case "VIDEO" -> "video/mp4".equals(contentType);
            case "CONFIRMATION" -> image || document;
            case "CUSTOM" -> image || document || "video/mp4".equals(contentType);
            default -> false;
        };
        if (!valid) throw new ServiceException(materialLabel(type) + "文件类型不支持");
        if ("CUSTOM".equals(type)) normalizeRequired(materialName, "自定义资料名称", 50);
    }

    private int materialLimit(String type) {
        return switch (type) { case "PHOTO" -> 9; case "VIDEO" -> 3; case "CONFIRMATION" -> 1; default -> 10; };
    }

    private String materialLabel(String type) {
        return switch (type) { case "PHOTO" -> "提车照片"; case "VIDEO" -> "提车视频"; case "CONFIRMATION" -> "交车确认书"; default -> "自定义资料"; };
    }

    private String normalizeRequired(String value, String label, int maxLength) {
        String normalized = value == null ? null : value.trim();
        if (!hasText(normalized)) throw new ServiceException(label + "不能为空");
        if (normalized.length() > maxLength) throw new ServiceException(label + "不能超过" + maxLength + "字");
        return normalized;
    }

    private boolean hasText(String value) { return value != null && !value.trim().isEmpty(); }

    private String ownerName(Long userId) {
        if (userId == null) return null;
        DistUser user = distUserService.getById(userId);
        return user == null ? null : (hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
    }
}
