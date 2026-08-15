package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarFinanceMaterial;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.vo.OwnerLoanApplicationVO;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarFinanceMaterialMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 车主侧购车资料的安全上传与提交流程。
 *
 * <p>历史接口路径仍保留 loan 名称以兼容已发布 App；实际规则按订单付款方式分流：贷款订单
 * 需要完整授信资料，全款订单仅归档身份和驾驶证资料，且全款资料上传后直接视为审核通过。</p>
 */
@Service
@RequiredArgsConstructor
public class OwnerLoanApplicationService {
    public static final Set<String> LOAN_REQUIRED_TYPES = new LinkedHashSet<>(List.of(
        "credit_report",
        "id_card_front",
        "id_card_back",
        "driver_license_front",
        "driver_license_back",
        "bank_card",
        "bank_statement"
    ));
    public static final Set<String> FULL_REQUIRED_TYPES = new LinkedHashSet<>(List.of(
        "id_card_front", "id_card_back", "driver_license_front", "driver_license_back"
    ));
    public static final Set<String> OPTIONAL_TYPES = Set.of(
        "property_certificate", "social_security_certificate"
    );

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarFinanceCaseMapper caseMapper;
    private final CarFinanceMaterialMapper materialMapper;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties objectStorageProperties;
    private final BusinessOutboxService outboxService;
    private final OrderDepartmentTaskService orderDepartmentTaskService;

    public void validateUpload(Long ownerUserId, Long orderId, String materialType) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效后才能上传贷款资料");
        }
        String type = normalizeType(order.getPaymentType(), materialType);
        assertMaterialUploadAllowed(order, type);
    }

    @Transactional(rollbackFor = Exception.class)
    public CarFinanceMaterial registerMaterial(Long ownerUserId, Long orderId, String materialType,
                                               String fileName, String objectKey) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效后才能提交贷款资料");
        }
        String type = normalizeType(order.getPaymentType(), materialType);
        if (!objectKey.startsWith("finance/material/owner-" + ownerUserId + "/order-" + orderId + "/")) {
            throw new ServiceException("贷款资料不属于当前购车人和订单");
        }
        CarFinanceCase financeCase = ensureCase(order, type);
        /*
         * 必交资料按类型保留一份，重新上传表示替换并重新审核；选交资料用于补充证明，
         * 每次上传都必须形成独立记录，避免后一份文件覆盖前一份可供金融人员核验的资料。
         */
        CarFinanceMaterial existing = isOptionalLoanMaterial(order.getPaymentType(), type) ? null
            : materialMapper.selectOne(new LambdaQueryWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
                .eq(CarFinanceMaterial::getMaterialType, type).last("LIMIT 1"));
        if (existing != null) {
            /*
             * 每种必交资料只能保留一份。再次上传不是新增附件，而是替换原资料；贷款资料
             * 替换后必须重新审核，全款资料依业务口径继续自动通过。
             */
            applyMaterialContent(existing, order.getPaymentType(), fileName, objectKey, ownerUserId);
            if (materialMapper.updateById(existing) != 1) {
                throw new ServiceException("更新购车资料失败");
            }
            return existing;
        }
        CarFinanceMaterial material = new CarFinanceMaterial();
        material.setFinanceCaseId(financeCase.getId());
        material.setMaterialType(type);
        material.setFileName(fileName);
        material.setObjectKey(objectKey);
        material.setCreateBy("owner:" + ownerUserId);
        applyMaterialContent(material, order.getPaymentType(), fileName, objectKey, ownerUserId);
        if (materialMapper.insert(material) != 1) throw new ServiceException("登记贷款资料失败");
        return material;
    }

    public OwnerLoanApplicationVO get(Long ownerUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        CarFinanceCase financeCase = caseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId).last("LIMIT 1"));
        List<CarFinanceMaterial> materials = financeCase == null ? List.of()
            : materialMapper.selectList(new LambdaQueryWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
                .orderByAsc(CarFinanceMaterial::getId));
        Set<String> requiredTypes = requiredTypes(order.getPaymentType());
        List<String> missing = "funded".equals(financeCase == null ? null : financeCase.getStatus())
            ? missingTypesIncludingUnavailableObjects(materials, requiredTypes)
            : missingTypes(materials, requiredTypes);
        return OwnerLoanApplicationVO.builder()
            .orderId(orderId)
            .orderNo(order.getOrderNo())
            .paymentType(order.getPaymentType().getValue())
            .status(financeCase == null ? "not_started" : financeCase.getStatus())
            .financeCase(financeCase)
            .materials(materials)
            .requiredMaterialTypes(new ArrayList<>(requiredTypes))
            .missingRequiredMaterialTypes(missing)
            .canSubmit(PaymentType.LOAN.equals(order.getPaymentType()) && financeCase != null
                && List.of("draft", "rejected").contains(financeCase.getStatus())
                && missing.isEmpty())
            .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public OwnerLoanApplicationVO submit(Long ownerUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (PaymentType.FULL.equals(order.getPaymentType())) {
            return get(ownerUserId, orderId);
        }
        CarFinanceCase financeCase = caseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId).last("LIMIT 1"));
        if (financeCase == null) throw new ServiceException("请先上传贷款资料再提交申请");
        List<CarFinanceMaterial> materials = materialMapper.selectList(
            new LambdaQueryWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId()));
        List<String> missing = missingTypes(materials, requiredTypes(order.getPaymentType()));
        if (!missing.isEmpty()) {
            throw new ServiceException("缺少必需的贷款资料：" + String.join(",", missing));
        }
        if (!List.of("draft", "rejected").contains(financeCase.getStatus())) {
            return get(ownerUserId, orderId);
        }
        LocalDateTime submittedTime = LocalDateTime.now();
        if (caseMapper.update(null, new LambdaUpdateWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getId, financeCase.getId())
            .in(CarFinanceCase::getStatus, "draft", "rejected")
            .set(CarFinanceCase::getStatus, "material_review")
            .set(CarFinanceCase::getSubmittedTime, submittedTime)
            .set(CarFinanceCase::getRejectionReason, null)
            .set(CarFinanceCase::getUpdateBy, "owner:" + ownerUserId)) != 1) {
            throw new ServiceException("贷款申请状态已变化，请刷新后重试");
        }
        orderDepartmentTaskService.ensurePurchaseTasks(orderId);
        outboxService.append("car_order", orderId, "LOAN_MATERIALS_SUBMITTED",
            "LOAN_MATERIALS_SUBMITTED:" + financeCase.getId() + ":" + submittedTime,
            java.util.Map.of("orderId", orderId, "financeCaseId", financeCase.getId(),
                "ownerUserId", ownerUserId, "submittedTime", submittedTime.toString()));
        return get(ownerUserId, orderId);
    }

    public String getMaterialUrl(Long ownerUserId, Long orderId, Long materialId) {
        CarFinanceMaterial material = requireOwnerMaterial(ownerUserId, orderId, materialId);
        return objectStorageService.createPresignedPreviewUrl(
            objectStorageProperties.getPrivateBucket(), material.getObjectKey());
    }

    public String getMaterialFileName(Long ownerUserId, Long orderId, Long materialId) {
        return requireOwnerMaterial(ownerUserId, orderId, materialId).getFileName();
    }

    private CarFinanceMaterial requireOwnerMaterial(Long ownerUserId, Long orderId, Long materialId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        CarFinanceCase financeCase = caseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, order.getId()).last("LIMIT 1"));
        CarFinanceMaterial material = financeCase == null ? null : materialMapper.selectOne(
            new LambdaQueryWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getId, materialId)
            .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId()).last("LIMIT 1"));
        if (material == null) throw new ServiceException("贷款资料不存在");
        return material;
    }

    private CarFinanceCase ensureCase(CarOrder order, String materialType) {
        CarFinanceCase existing = caseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getOrderId, order.getId()).last("LIMIT 1"));
        if (existing != null) {
            assertMaterialUploadAllowed(order, existing, materialType);
            return existing;
        }
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        CarFinanceCase financeCase = new CarFinanceCase();
        financeCase.setOrderId(order.getId());
        financeCase.setStatus(PaymentType.FULL.equals(order.getPaymentType()) ? "approved" : "draft");
        if (info != null) {
            financeCase.setApprovedAmountCents(info.getLoanAmountCents());
            financeCase.setTotalPeriods(info.getLoanYears() == null ? null : info.getLoanYears() * 12);
            financeCase.setMonthlyPaymentCents(info.getMonthlyPaymentCents());
            // 订单快照已有首期还款日时一并带入自动创建的金融档案，避免后续流转时丢失还款计划起点。
            financeCase.setFirstRepaymentDate(info.getNextPaymentDate());
        }
        financeCase.setCreateBy("owner:" + resolveOrderOwnerUserId(order));
        try {
            if (caseMapper.insert(financeCase) != 1) throw new ServiceException("创建贷款档案失败");
        } catch (DuplicateKeyException exception) {
            CarFinanceCase concurrent = caseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getOrderId, order.getId()).last("LIMIT 1"));
            if (concurrent == null) throw exception;
            return concurrent;
        }
        return financeCase;
    }

    /**
     * 上传接口会先写入对象存储，再登记到金融资料表。必须在写入对象前复用与建档一致的
     * 状态校验，避免已放款、还款或结清订单被前端“修改”按钮触发上传后，因资料登记被拒绝
     * 而遗留无人引用的私有对象。
     */
    private void assertMaterialUploadAllowed(CarOrder order, String materialType) {
        CarFinanceCase existing = caseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, order.getId()).last("LIMIT 1"));
        if (existing != null) {
            assertMaterialUploadAllowed(order, existing, materialType);
        }
    }

    private void assertMaterialUploadAllowed(CarOrder order, CarFinanceCase financeCase, String materialType) {
        // 全款资料首份上传即自动审核通过；后续三份必交资料仍需继续归档，不能按贷款放款状态拦截。
        if (PaymentType.FULL.equals(order.getPaymentType())) {
            return;
        }
        if (!List.of("draft", "rejected", "material_review").contains(financeCase.getStatus())) {
            // 历史异常档案已放款但仍需补充选交证明时，允许追加，不允许替换任一既有资料。
            if ("funded".equals(financeCase.getStatus()) && isOptionalLoanMaterial(order.getPaymentType(), materialType)) {
                return;
            }
            if ("funded".equals(financeCase.getStatus()) && isOutstandingRequiredMaterial(financeCase.getId(), materialType)) {
                /*
                 * 兼容历史上被错误推进到已放款、但资料不完整的档案：只允许补齐缺失或已驳回的
                 * 必交资料。已审核通过的必交资料仍不可替换；选交资料由上方分支按追加记录处理。
                 */
                return;
            }
            throw new ServiceException("金融审核已开始，只能按审核要求补充资料");
        }
    }

    private boolean isOptionalLoanMaterial(PaymentType paymentType, String materialType) {
        return PaymentType.LOAN.equals(paymentType) && OPTIONAL_TYPES.contains(materialType);
    }

    private boolean isOutstandingRequiredMaterial(Long financeCaseId, String materialType) {
        if (!LOAN_REQUIRED_TYPES.contains(materialType)) {
            return false;
        }
        CarFinanceMaterial material = materialMapper.selectOne(new LambdaQueryWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getFinanceCaseId, financeCaseId)
            .eq(CarFinanceMaterial::getMaterialType, materialType)
            .last("LIMIT 1"));
        return material == null || "rejected".equals(material.getReviewStatus())
            || !objectStorageService.exists(objectStorageProperties.getPrivateBucket(), material.getObjectKey());
    }

    private CarOrder requireOwnerOrder(Long ownerUserId, Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        if (!Objects.equals(resolveOrderOwnerUserId(order), ownerUserId)) {
            throw new ServiceException("只能由该订单的购车人本人管理贷款资料");
        }
        if (order.getPaymentType() == null) {
            throw new ServiceException("订单付款方式缺失，不能提交购车资料");
        }
        return order;
    }

    private String normalizeType(PaymentType paymentType, String materialType) {
        String value = materialType == null ? "" : materialType.trim().toLowerCase();
        if (!requiredTypes(paymentType).contains(value)
            && (!PaymentType.LOAN.equals(paymentType) || !OPTIONAL_TYPES.contains(value))) {
            throw new ServiceException("当前订单不支持该资料类型");
        }
        return value;
    }

    private Set<String> requiredTypes(PaymentType paymentType) {
        return PaymentType.FULL.equals(paymentType) ? FULL_REQUIRED_TYPES : LOAN_REQUIRED_TYPES;
    }

    private List<String> missingTypes(List<CarFinanceMaterial> materials, Set<String> requiredTypes) {
        Set<String> present = materials.stream()
            .filter(item -> !"rejected".equals(item.getReviewStatus()))
            .map(CarFinanceMaterial::getMaterialType).collect(Collectors.toSet());
        return requiredTypes.stream().filter(type -> !present.contains(type)).collect(Collectors.toList());
    }

    /**
     * 已放款的历史档案理论上不应再缺少资料，但旧数据可能只保留了数据库记录而对象已被清理。
     * 此时将对应必交类型视为缺失，页面才能开放补传入口；存储访问故障由 exists 方法继续抛出，
     * 不会把权限或网络问题错误地显示为“文件已丢失”。
     */
    private List<String> missingTypesIncludingUnavailableObjects(List<CarFinanceMaterial> materials,
                                                                   Set<String> requiredTypes) {
        Set<String> missing = new LinkedHashSet<>(missingTypes(materials, requiredTypes));
        Set<String> unavailable = materials.stream()
            .filter(item -> requiredTypes.contains(item.getMaterialType()))
            .filter(item -> !"rejected".equals(item.getReviewStatus()))
            .filter(item -> !objectStorageService.exists(objectStorageProperties.getPrivateBucket(), item.getObjectKey()))
            .map(CarFinanceMaterial::getMaterialType)
            .collect(Collectors.toSet());
        return requiredTypes.stream()
            .filter(type -> unavailable.contains(type) || missing.contains(type))
            .collect(Collectors.toList());
    }

    private void applyMaterialContent(CarFinanceMaterial material, PaymentType paymentType, String fileName,
                                      String objectKey, Long ownerUserId) {
        material.setFileName(fileName);
        material.setObjectKey(objectKey);
        material.setUpdateBy("owner:" + ownerUserId);
        if (PaymentType.FULL.equals(paymentType)) {
            material.setReviewStatus("approved");
            material.setReviewRemark("全款订单必交资料上传即自动通过");
            material.setReviewedBy("system:full-payment");
            material.setReviewedTime(LocalDateTime.now());
        } else {
            material.setReviewStatus("pending");
            material.setReviewRemark(null);
            material.setReviewedBy(null);
            material.setReviewedTime(null);
        }
    }

    private Long resolveOrderOwnerUserId(CarOrder order) {
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }
}
