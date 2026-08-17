package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarFinanceMaterial;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.vo.OwnerLoanApplicationVO;
import com.ruoyi.backend.entity.vo.OwnerLoanMaterialVO;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarFinanceMaterialMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 车主侧购车资料的私有上传、版本管理与提交流程。 */
@Service
@RequiredArgsConstructor
public class OwnerLoanApplicationService {
    public static final String OTHER_TYPE = "other";
    public static final int MAX_FILES_PER_GROUP = 10;
    public static final int MAX_OTHER_GROUPS = 10;
    public static final long MAX_FILE_SIZE = 20L * 1024L * 1024L;

    public static final Set<String> LOAN_REQUIRED_TYPES = new LinkedHashSet<>(List.of(
        "credit_report", "id_card_front", "id_card_back", "driver_license_front",
        "driver_license_back", "bank_card", "bank_statement"
    ));
    public static final Set<String> FULL_REQUIRED_TYPES = new LinkedHashSet<>(List.of(
        "id_card_front", "id_card_back", "driver_license_front", "driver_license_back"
    ));
    public static final Set<String> SINGLE_TYPES = Set.of(
        "credit_report", "id_card_front", "id_card_back", "driver_license_front",
        "driver_license_back", "bank_card"
    );
    public static final Set<String> MULTI_TYPES = Set.of(
        "bank_statement", "property_certificate", "social_security_certificate", OTHER_TYPE
    );
    public static final Set<String> OPTIONAL_TYPES = Set.of(
        "property_certificate", "social_security_certificate", OTHER_TYPE
    );
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "pdf");

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarFinanceCaseMapper caseMapper;
    private final CarFinanceMaterialMapper materialMapper;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties objectStorageProperties;
    private final BusinessOutboxService outboxService;
    private final OrderDepartmentTaskService orderDepartmentTaskService;

    /** 兼容旧调用；HTTP 上传入口应使用包含名称、替代目标和文件的完整校验方法。 */
    public void validateUpload(Long ownerUserId, Long orderId, String materialType) {
        validateUpload(ownerUserId, orderId, materialType, null, null, null);
    }

    public void validateUpload(Long ownerUserId, Long orderId, String materialType, String materialName,
                               Long replaceMaterialId, MultipartFile file) {
        CarOrder order = requireUploadReadyOrder(ownerUserId, orderId);
        String type = normalizeType(order.getPaymentType(), materialType);
        String normalizedName = normalizeMaterialName(type, materialName);
        validateFile(file);
        CarFinanceCase financeCase = findCase(orderId);
        if (financeCase == null) {
            if (replaceMaterialId != null) {
                throw new ServiceException("首次上传资料不能指定替换附件");
            }
            return;
        }
        assertUploadAllowed(order, financeCase, type, normalizedName, replaceMaterialId,
            currentMaterials(financeCase.getId()));
    }

    /** 兼容既有内部调用，新增上传入口必须传递 materialName 和 replaceMaterialId。 */
    @Transactional(rollbackFor = Exception.class)
    public CarFinanceMaterial registerMaterial(Long ownerUserId, Long orderId, String materialType,
                                               String fileName, String objectKey) {
        return registerMaterial(ownerUserId, orderId, materialType, null, null, fileName, objectKey);
    }

    @Transactional(rollbackFor = Exception.class)
    public CarFinanceMaterial registerMaterial(Long ownerUserId, Long orderId, String materialType,
                                               String materialName, Long replaceMaterialId,
                                               String fileName, String objectKey) {
        CarOrder order = requireUploadReadyOrder(ownerUserId, orderId);
        String type = normalizeType(order.getPaymentType(), materialType);
        String normalizedName = normalizeMaterialName(type, materialName);
        validateStoredFileName(fileName);
        String expectedPrefix = "finance/material/owner-" + ownerUserId + "/order-" + orderId + "/";
        if (objectKey == null || !objectKey.startsWith(expectedPrefix)) {
            throw new ServiceException("贷款资料不属于当前购车人和订单");
        }

        CarFinanceCase financeCase = ensureCase(order);
        caseMapper.lockById(financeCase.getId());
        financeCase = caseMapper.selectById(financeCase.getId());
        if (financeCase == null) {
            throw new ServiceException("贷款档案不存在");
        }
        List<CarFinanceMaterial> current = currentMaterials(financeCase.getId());
        Replacement replacement = assertUploadAllowed(
            order, financeCase, type, normalizedName, replaceMaterialId, current);

        if (replacement.oldMaterial() != null) {
            CarFinanceMaterial old = replacement.oldMaterial();
            int updated = materialMapper.update(null, new LambdaUpdateWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getId, old.getId())
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
                .eq(CarFinanceMaterial::getIsCurrent, true)
                .set(CarFinanceMaterial::getIsCurrent, false)
                .set(CarFinanceMaterial::getUpdateBy, "owner:" + ownerUserId));
            if (updated != 1) {
                throw new ServiceException("资料版本已变化，请刷新后重试");
            }
        }

        CarFinanceMaterial material = new CarFinanceMaterial();
        material.setFinanceCaseId(financeCase.getId());
        material.setMaterialType(replacement.materialType());
        material.setMaterialName(replacement.materialName());
        material.setFileName(fileName.trim());
        material.setObjectKey(objectKey);
        material.setIsCurrent(true);
        material.setReplacesMaterialId(replacement.oldMaterial() == null ? null : replacement.oldMaterial().getId());
        material.setCreateBy("owner:" + ownerUserId);
        applyReviewDefaults(material, order.getPaymentType(), ownerUserId);
        try {
            if (materialMapper.insert(material) != 1) {
                throw new ServiceException("登记贷款资料失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new ServiceException("该驳回资料已完成补传，请刷新后查看");
        }
        return material;
    }

    public OwnerLoanApplicationVO get(Long ownerUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        CarFinanceCase financeCase = findCase(orderId);
        List<CarFinanceMaterial> materials = financeCase == null ? List.of()
            : materialMapper.selectList(new LambdaQueryWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
                .orderByAsc(CarFinanceMaterial::getId));
        List<CarFinanceMaterial> current = materials.stream().filter(this::isCurrent).collect(Collectors.toList());
        Set<String> requiredTypes = requiredTypes(order.getPaymentType());
        List<String> missing = "funded".equals(financeCase == null ? null : financeCase.getStatus())
            ? missingTypesIncludingUnavailableObjects(current, requiredTypes)
            : missingTypes(current, requiredTypes);
        boolean currentRejected = current.stream().anyMatch(item -> "rejected".equals(item.getReviewStatus()));
        return OwnerLoanApplicationVO.builder()
            .orderId(orderId)
            .orderNo(order.getOrderNo())
            .paymentType(order.getPaymentType().getValue())
            .status(financeCase == null ? "not_started" : financeCase.getStatus())
            .financeCase(financeCase)
            .materials(materials.stream().map(this::toOwnerMaterialVo).collect(Collectors.toList()))
            .requiredMaterialTypes(new ArrayList<>(requiredTypes))
            .missingRequiredMaterialTypes(missing)
            .canSubmit(PaymentType.LOAN.equals(order.getPaymentType()) && financeCase != null
                && List.of("draft", "rejected").contains(financeCase.getStatus())
                && missing.isEmpty() && !currentRejected)
            .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public OwnerLoanApplicationVO submit(Long ownerUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (PaymentType.FULL.equals(order.getPaymentType())) {
            return get(ownerUserId, orderId);
        }
        CarFinanceCase financeCase = findCase(orderId);
        if (financeCase == null) {
            throw new ServiceException("请先上传贷款资料再提交申请");
        }
        caseMapper.lockById(financeCase.getId());
        financeCase = caseMapper.selectById(financeCase.getId());
        if (financeCase == null) {
            throw new ServiceException("贷款档案不存在，请刷新后重试");
        }
        if (!List.of("draft", "rejected").contains(financeCase.getStatus())) {
            return get(ownerUserId, orderId);
        }
        List<CarFinanceMaterial> current = currentMaterials(financeCase.getId());
        List<String> missing = missingTypes(current, LOAN_REQUIRED_TYPES);
        if (!missing.isEmpty()) {
            throw new ServiceException("缺少必需的贷款资料：" + String.join(",", missing));
        }
        if (current.stream().anyMatch(item -> "rejected".equals(item.getReviewStatus()))) {
            throw new ServiceException("仍有被驳回资料未补传，请按驳回附件逐份重新上传");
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

    /** 上传成功也只返回车主可见字段，避免把私有对象键作为接口契约泄露给客户端。 */
    public OwnerLoanMaterialVO toOwnerMaterialVO(CarFinanceMaterial material) {
        if (material == null) {
            throw new ServiceException("贷款资料不存在");
        }
        return toOwnerMaterialVo(material);
    }

    private Replacement assertUploadAllowed(CarOrder order, CarFinanceCase financeCase, String requestedType,
                                            String requestedName, Long replaceMaterialId,
                                            List<CarFinanceMaterial> current) {
        if (PaymentType.FULL.equals(order.getPaymentType())) {
            return resolveDraftOrFullReplacement(financeCase, requestedType, requestedName, replaceMaterialId, current);
        }
        if ("rejected".equals(financeCase.getStatus())) {
            if (replaceMaterialId == null) {
                throw new ServiceException("案件驳回后只能重新上传具体被驳回的附件");
            }
            CarFinanceMaterial old = requireReplacementTarget(financeCase, replaceMaterialId, current);
            if (!"rejected".equals(old.getReviewStatus())) {
                throw new ServiceException("只能重新上传当前已驳回的附件");
            }
            if (!requestedType.equals(old.getMaterialType())) {
                throw new ServiceException("补传资料类型必须与被驳回附件一致");
            }
            // 补传必须继承原类型和自定义名称，不能借替换入口改变资料分组。
            return new Replacement(old.getMaterialType(), old.getMaterialName(), old);
        }
        if (!"draft".equals(financeCase.getStatus())) {
            throw new ServiceException("资料已提交审核，当前不能上传或修改附件");
        }
        return resolveDraftOrFullReplacement(financeCase, requestedType, requestedName, replaceMaterialId, current);
    }

    private Replacement resolveDraftOrFullReplacement(CarFinanceCase financeCase, String type, String materialName,
                                                       Long replaceMaterialId, List<CarFinanceMaterial> current) {
        CarFinanceMaterial old = replaceMaterialId == null ? null
            : requireReplacementTarget(financeCase, replaceMaterialId, current);
        if (SINGLE_TYPES.contains(type)) {
            CarFinanceMaterial existing = current.stream()
                .filter(item -> type.equals(item.getMaterialType())).findFirst().orElse(null);
            if (existing != null && old == null) {
                throw new ServiceException("重新上传单份资料时必须指定被替换附件");
            }
            if (old != null && (!type.equals(old.getMaterialType()) || !SINGLE_TYPES.contains(old.getMaterialType()))) {
                throw new ServiceException("替换附件与资料类型不一致");
            }
            return new Replacement(type, null, old);
        }
        if (old != null) {
            if (!"rejected".equals(old.getReviewStatus())) {
                throw new ServiceException("多份资料只能追加；仅已驳回附件允许按原位置补传");
            }
            return new Replacement(old.getMaterialType(), old.getMaterialName(), old);
        }
        validateMultiLimits(type, materialName, current);
        return new Replacement(type, materialName, null);
    }

    private void validateMultiLimits(String type, String materialName, List<CarFinanceMaterial> current) {
        if (!MULTI_TYPES.contains(type)) {
            throw new ServiceException("当前资料类型不支持多份上传");
        }
        if (OTHER_TYPE.equals(type)) {
            Set<String> names = current.stream()
                .filter(item -> OTHER_TYPE.equals(item.getMaterialType()))
                .map(CarFinanceMaterial::getMaterialName).filter(Objects::nonNull).collect(Collectors.toSet());
            if (!names.contains(materialName) && names.size() >= MAX_OTHER_GROUPS) {
                throw new ServiceException("其他证明最多添加10个名称分组");
            }
            long groupCount = current.stream().filter(item -> OTHER_TYPE.equals(item.getMaterialType()))
                .filter(item -> Objects.equals(materialName, item.getMaterialName())).count();
            if (groupCount >= MAX_FILES_PER_GROUP) {
                throw new ServiceException("同一其他证明最多上传10份附件");
            }
            return;
        }
        long count = current.stream().filter(item -> type.equals(item.getMaterialType())).count();
        if (count >= MAX_FILES_PER_GROUP) {
            throw new ServiceException("同类资料最多上传10份附件");
        }
    }

    private CarFinanceMaterial requireReplacementTarget(CarFinanceCase financeCase, Long materialId,
                                                        List<CarFinanceMaterial> current) {
        return current.stream().filter(item -> Objects.equals(item.getId(), materialId)).findFirst()
            .orElseThrow(() -> new ServiceException("被替换附件不是当前版本或不属于该订单"));
    }

    private CarFinanceMaterial requireOwnerMaterial(Long ownerUserId, Long orderId, Long materialId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        CarFinanceCase financeCase = findCase(order.getId());
        CarFinanceMaterial material = financeCase == null ? null : materialMapper.selectOne(
            new LambdaQueryWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getId, materialId)
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId()).last("LIMIT 1"));
        if (material == null) {
            throw new ServiceException("贷款资料不存在");
        }
        return material;
    }

    private CarFinanceCase ensureCase(CarOrder order) {
        CarFinanceCase existing = findCase(order.getId());
        if (existing != null) {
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
            financeCase.setFirstRepaymentDate(info.getNextPaymentDate());
        }
        financeCase.setCreateBy("owner:" + resolveOrderOwnerUserId(order));
        try {
            if (caseMapper.insert(financeCase) != 1) {
                throw new ServiceException("创建贷款档案失败");
            }
        } catch (DuplicateKeyException exception) {
            CarFinanceCase concurrent = findCase(order.getId());
            if (concurrent == null) {
                throw exception;
            }
            return concurrent;
        }
        return financeCase;
    }

    private CarFinanceCase findCase(Long orderId) {
        return caseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId).last("LIMIT 1"));
    }

    private List<CarFinanceMaterial> currentMaterials(Long financeCaseId) {
        return materialMapper.selectList(new LambdaQueryWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getFinanceCaseId, financeCaseId)
            .eq(CarFinanceMaterial::getIsCurrent, true)
            .orderByAsc(CarFinanceMaterial::getId));
    }

    private CarOrder requireUploadReadyOrder(Long ownerUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效后才能上传贷款资料");
        }
        return order;
    }

    private CarOrder requireOwnerOrder(Long ownerUserId, Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("购车订单不存在");
        }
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
        Set<String> allowed = PaymentType.FULL.equals(paymentType)
            ? FULL_REQUIRED_TYPES : union(LOAN_REQUIRED_TYPES, OPTIONAL_TYPES);
        if (!allowed.contains(value)) {
            throw new ServiceException("当前订单不支持该资料类型");
        }
        return value;
    }

    private Set<String> union(Set<String> left, Set<String> right) {
        Set<String> values = new LinkedHashSet<>(left);
        values.addAll(right);
        return values;
    }

    private String normalizeMaterialName(String type, String materialName) {
        if (!OTHER_TYPE.equals(type)) {
            return null;
        }
        String value = materialName == null ? "" : materialName.trim().replaceAll("\\s+", " ");
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > 30) {
            throw new ServiceException("其他证明名称长度必须为1至30个字符");
        }
        return value;
    }

    private void validateFile(MultipartFile file) {
        if (file == null) {
            return;
        }
        if (file.isEmpty()) {
            throw new ServiceException("请选择需要上传的资料文件");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ServiceException("单个资料文件不能超过20MB");
        }
        validateStoredFileName(file.getOriginalFilename());
    }

    private void validateStoredFileName(String fileName) {
        String value = fileName == null ? "" : fileName.trim();
        if (value.isEmpty() || value.codePointCount(0, value.length()) > 128) {
            throw new ServiceException("资料文件名不能为空且不能超过128个字符");
        }
        int dot = value.lastIndexOf('.');
        String extension = dot < 0 ? "" : value.substring(dot + 1).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new ServiceException("贷款资料仅支持JPG、PNG、WebP或PDF格式");
        }
    }

    private Set<String> requiredTypes(PaymentType paymentType) {
        return PaymentType.FULL.equals(paymentType) ? FULL_REQUIRED_TYPES : LOAN_REQUIRED_TYPES;
    }

    private List<String> missingTypes(List<CarFinanceMaterial> materials, Set<String> requiredTypes) {
        Set<String> present = materials.stream().map(CarFinanceMaterial::getMaterialType).collect(Collectors.toSet());
        return requiredTypes.stream().filter(type -> !present.contains(type)).collect(Collectors.toList());
    }

    private List<String> missingTypesIncludingUnavailableObjects(List<CarFinanceMaterial> materials,
                                                                  Set<String> requiredTypes) {
        Set<String> missing = new LinkedHashSet<>(missingTypes(materials, requiredTypes));
        Set<String> unavailable = materials.stream()
            .filter(item -> requiredTypes.contains(item.getMaterialType()))
            .filter(item -> !"rejected".equals(item.getReviewStatus()))
            .filter(item -> !objectStorageService.exists(objectStorageProperties.getPrivateBucket(), item.getObjectKey()))
            .map(CarFinanceMaterial::getMaterialType).collect(Collectors.toSet());
        return requiredTypes.stream()
            .filter(type -> unavailable.contains(type) || missing.contains(type)).collect(Collectors.toList());
    }

    private void applyReviewDefaults(CarFinanceMaterial material, PaymentType paymentType, Long ownerUserId) {
        material.setUpdateBy("owner:" + ownerUserId);
        if (PaymentType.FULL.equals(paymentType)) {
            material.setReviewStatus("approved");
            material.setReviewRemark("全款订单必交资料上传即自动通过");
            material.setReviewedBy("system:full-payment");
            material.setReviewedTime(LocalDateTime.now());
        } else {
            material.setReviewStatus("pending");
        }
    }

    private OwnerLoanMaterialVO toOwnerMaterialVo(CarFinanceMaterial material) {
        return OwnerLoanMaterialVO.builder()
            .id(material.getId()).materialType(material.getMaterialType()).materialName(material.getMaterialName())
            .fileName(material.getFileName()).reviewStatus(material.getReviewStatus())
            .reviewRemark(material.getReviewRemark()).isCurrent(isCurrent(material))
            .replacesMaterialId(material.getReplacesMaterialId()).createTime(material.getCreateTime()).build();
    }

    private boolean isCurrent(CarFinanceMaterial material) {
        // 兼容迁移前构造的测试数据和极少数旧环境快照：空值按当前版本处理。
        return !Boolean.FALSE.equals(material.getIsCurrent());
    }

    private Long resolveOrderOwnerUserId(CarOrder order) {
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private record Replacement(String materialType, String materialName, CarFinanceMaterial oldMaterial) {
    }
}
