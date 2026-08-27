package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarFinanceApplication;
import com.ruoyi.backend.entity.domain.CarFinanceMaterial;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.vo.OwnerLoanApplicationVO;
import com.ruoyi.backend.entity.vo.OwnerLoanApplicationFormVO;
import com.ruoyi.backend.entity.vo.OwnerLoanMaterialVO;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarFinanceApplicationMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.mapper.CarFinanceMaterialMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.backend.entity.dto.OwnerLoanApplicationSaveDTO;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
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
    private static final Pattern PERSON_NAME_PATTERN = Pattern.compile("^[\\u4e00-\\u9fa5A-Za-z· ]{2,50}$");
    private static final Pattern MOBILE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern EMPLOYER_PHONE_PATTERN = Pattern.compile("^(1[3-9]\\d{9}|0\\d{2,3}-?\\d{7,8})$");

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarFinanceCaseMapper caseMapper;
    private final CarFinanceApplicationMapper applicationMapper;
    private final CarFinanceMaterialMapper materialMapper;
    private final CarVariantMapper variantMapper;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties objectStorageProperties;
    private final BusinessOutboxService outboxService;
    private final OrderDepartmentTaskService orderDepartmentTaskService;

    public OwnerLoanApplicationFormVO getApplication(Long ownerUserId, Long orderId) {
        CarOrder order = requireLoanOwnerOrder(ownerUserId, orderId);
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        CarFinanceCase financeCase = findCase(orderId);
        CarFinanceApplication application = findApplication(orderId);
        Long amount = application == null ? applicationAmountSnapshot(info, financeCase)
            : application.getApplicationAmountCents();
        String variantName = null;
        if (info != null && info.getVariantId() != null) {
            var variant = variantMapper.selectById(info.getVariantId());
            variantName = variant == null ? null : variant.getName();
        }
        return OwnerLoanApplicationFormVO.builder().orderId(orderId)
            // 旧数据可能尚未回填快照，此处仅为兼容迁移前记录；新申请始终返回首次保存值。
            .orderNo(application == null || application.getOrderNoSnapshot() == null
                ? order.getOrderNo() : application.getOrderNoSnapshot())
            .variantName(application == null || application.getVariantNameSnapshot() == null
                ? variantName : application.getVariantNameSnapshot())
            .carPriceCents(application == null || application.getCarPriceCentsSnapshot() == null
                ? (info == null ? null : info.getCarPriceCents()) : application.getCarPriceCentsSnapshot())
            .applicationAmountCents(amount).editable(isApplicationEditable(financeCase)).application(application).build();
    }

    @Transactional(rollbackFor = Exception.class)
    public OwnerLoanApplicationFormVO saveApplication(Long ownerUserId, Long orderId,
                                                       OwnerLoanApplicationSaveDTO source) {
        CarOrder order = requireLoanOwnerOrder(ownerUserId, orderId);
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效后才能填写贷款申请信息");
        }
        // HTTP 层的 Bean Validation 负责快速反馈，服务层仍需独立校验，防止内部调用绕过业务口径。
        validateApplication(source);
        CarFinanceCase financeCase = lockApplicationCase(orderId);
        if (!isApplicationEditable(financeCase)) {
            throw new ServiceException("贷款资料已提交审核，申请信息不能再修改");
        }
        CarFinanceApplication application = findApplication(orderId);
        if (application == null) {
            CarOrderInfo info = orderInfoMapper.selectById(orderId);
            application = new CarFinanceApplication();
            application.setOrderId(orderId);
            application.setOrderNoSnapshot(order.getOrderNo());
            application.setCarPriceCentsSnapshot(info == null ? null : info.getCarPriceCents());
            if (info != null && info.getVariantId() != null) {
                var variant = variantMapper.selectById(info.getVariantId());
                application.setVariantNameSnapshot(variant == null ? null : variant.getName());
            }
            application.setApplicationAmountCents(applicationAmountSnapshot(info, financeCase));
            application.setCreateBy("owner:" + ownerUserId);
        }
        applyApplication(application, source);
        application.setUpdateBy("owner:" + ownerUserId);
        try {
            if (application.getId() == null) applicationMapper.insert(application);
            else applicationMapper.updateById(application);
        } catch (DuplicateKeyException ex) {
            // 首次保存并发冲突后必须重新锁定并检查状态，不能用旧的 draft 判断覆盖已提交申请。
            lockApplicationCase(orderId);
            CarFinanceApplication concurrent = findApplication(orderId);
            if (concurrent == null) throw ex;
            applyApplication(concurrent, source);
            concurrent.setUpdateBy("owner:" + ownerUserId);
            applicationMapper.updateById(concurrent);
        }
        return getApplication(ownerUserId, orderId);
    }

    /** 兼容旧调用；HTTP 上传入口应使用包含名称、替代目标和文件的完整校验方法。 */
    public void validateUpload(Long ownerUserId, Long orderId, String materialType) {
        validateUpload(ownerUserId, orderId, materialType, null, null, null);
    }

    public void validateUpload(Long ownerUserId, Long orderId, String materialType, String materialName,
                               Long replaceMaterialId, MultipartFile file) {
        CarOrder order = requireUploadReadyOrder(ownerUserId, orderId);
        String type = normalizeType(order.getPaymentType(), materialType);
        String normalizedName = normalizeMaterialName(type, materialName);
        if (PaymentType.LOAN.equals(order.getPaymentType())) assertApplicationCompleted(orderId);
        // 申请表是贷款资料上传的前置门禁；通过门禁后再校验文件大小、扩展名和内容魔数。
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
        return registerMaterial(ownerUserId, orderId, materialType, materialName, replaceMaterialId,
            fileName, objectKey, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public CarFinanceMaterial registerMaterial(Long ownerUserId, Long orderId, String materialType,
                                               String materialName, Long replaceMaterialId,
                                               String fileName, String objectKey, Long fileSize) {
        CarOrder order = requireUploadReadyOrder(ownerUserId, orderId);
        String type = normalizeType(order.getPaymentType(), materialType);
        String normalizedName = normalizeMaterialName(type, materialName);
        validateStoredFile(fileName, fileSize);
        if (PaymentType.LOAN.equals(order.getPaymentType())) assertApplicationCompleted(orderId);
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
                && isApplicationCompleted(orderId) && missing.isEmpty() && !currentRejected)
            .applicationCompleted(!PaymentType.LOAN.equals(order.getPaymentType()) || isApplicationCompleted(orderId))
            .build();
    }

    /**
     * 删除车主尚未提交审核的当前资料。金融档案行锁用于串行化删除、上传和提交，避免客户端在
     * 确认弹窗停留期间档案已经进入审核，仍把审核证据删除。对象清理发生在数据库事务提交前；
     * 清理失败会抛出异常并回滚资料记录删除，保留可重试的完整引用。
     */
    @Transactional(rollbackFor = Exception.class)
    public OwnerLoanApplicationVO deleteMaterial(Long ownerUserId, Long orderId, Long materialId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (!PaymentType.LOAN.equals(order.getPaymentType())) {
            throw new ServiceException("全款订单资料上传后不可删除");
        }
        CarFinanceCase financeCase = findCase(orderId);
        if (financeCase == null) {
            throw new ServiceException("贷款资料不存在");
        }
        caseMapper.lockById(financeCase.getId());
        financeCase = caseMapper.selectById(financeCase.getId());
        if (financeCase == null) {
            throw new ServiceException("贷款档案不存在，请刷新后重试");
        }
        if (!"draft".equals(financeCase.getStatus())) {
            throw new ServiceException("资料已提交审核，当前不能删除");
        }

        CarFinanceMaterial material = materialMapper.selectOne(new LambdaQueryWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getId, materialId)
            .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
            .eq(CarFinanceMaterial::getIsCurrent, true)
            .eq(CarFinanceMaterial::getReviewStatus, "pending")
            .last("LIMIT 1"));
        if (material == null) {
            throw new ServiceException("资料不存在、已审核或不是当前版本，请刷新后重试");
        }

        int deleted = materialMapper.delete(new LambdaQueryWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getId, material.getId())
            .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
            .eq(CarFinanceMaterial::getIsCurrent, true)
            .eq(CarFinanceMaterial::getReviewStatus, "pending"));
        if (deleted != 1) {
            throw new ServiceException("资料状态已变化，请刷新后重试");
        }
        objectStorageService.delete(objectStorageProperties.getPrivateBucket(), material.getObjectKey());
        return get(ownerUserId, orderId);
    }

    @Transactional(rollbackFor = Exception.class)
    public OwnerLoanApplicationVO submit(Long ownerUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (isNonLoanPurchase(order.getPaymentType())) {
            return get(ownerUserId, orderId);
        }
        assertApplicationCompleted(orderId);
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
        if (isNonLoanPurchase(order.getPaymentType())) {
            return resolveDraftOrFullReplacement(financeCase, requestedType, requestedName,
                replaceMaterialId, current);
        }
        if ("rejected".equals(financeCase.getStatus())) {
            if (replaceMaterialId == null) {
                if (SINGLE_TYPES.contains(requestedType)) {
                    return resolveMissingRequiredUpload(requestedType, requestedName, current);
                }
                return resolveDraftOrFullReplacement(financeCase, requestedType, requestedName,
                    null, current);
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
        if ("material_review".equals(financeCase.getStatus())) {
            if (replaceMaterialId != null) {
                throw new ServiceException("资料审核中不能替换已有附件");
            }
            // 审核中单份资料只能补齐缺失项；多份及选交资料允许追加，已有附件保持只读。
            if (SINGLE_TYPES.contains(requestedType)) {
                return resolveMissingRequiredUpload(requestedType, requestedName, current);
            }
            return resolveDraftOrFullReplacement(financeCase, requestedType, requestedName, null, current);
        }
        if (!"draft".equals(financeCase.getStatus())) {
            throw new ServiceException("资料已提交审核，当前不能上传或修改附件");
        }
        return resolveDraftOrFullReplacement(financeCase, requestedType, requestedName,
            replaceMaterialId, current);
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

    /** 审核中只允许补齐从未上传的必交类型，不能借此修改已进入审核链路的附件。 */
    private Replacement resolveMissingRequiredUpload(String type, String materialName,
                                                       List<CarFinanceMaterial> current) {
        if (!LOAN_REQUIRED_TYPES.contains(type)
            || current.stream().anyMatch(item -> type.equals(item.getMaterialType()))) {
            throw new ServiceException("当前只能补交尚未上传的必需贷款资料");
        }
        if (SINGLE_TYPES.contains(type)) {
            return new Replacement(type, null, null);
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
        CarFinanceApplication application = PaymentType.LOAN.equals(order.getPaymentType())
            ? findApplication(order.getId()) : null;
        CarFinanceCase financeCase = new CarFinanceCase();
        financeCase.setOrderId(order.getId());
        financeCase.setStatus(isNonLoanPurchase(order.getPaymentType()) ? "approved" : "draft");
        if (info != null && isNonLoanPurchase(order.getPaymentType())) {
            financeCase.setApprovedAmountCents(info.getLoanAmountCents());
            financeCase.setTotalPeriods(info.getLoanYears() == null ? null : info.getLoanYears() * 12);
            financeCase.setMonthlyPaymentCents(info.getMonthlyPaymentCents());
            financeCase.setFirstRepaymentDate(info.getNextPaymentDate());
        }
        if (application != null) {
            // 贷款草稿只继承车主首次保存的申请金额；审批方案由金融人员独立录入。
            financeCase.setApplicationAmountCents(application.getApplicationAmountCents());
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

    private CarFinanceCase lockApplicationCase(Long orderId) {
        CarFinanceCase financeCase = findCase(orderId);
        if (financeCase == null) {
            return null;
        }
        caseMapper.lockById(financeCase.getId());
        CarFinanceCase locked = caseMapper.selectById(financeCase.getId());
        if (locked == null) {
            throw new ServiceException("贷款档案不存在，请刷新后重试");
        }
        if (!isApplicationEditable(locked)) {
            throw new ServiceException("贷款资料已提交审核，申请信息不能再修改");
        }
        return locked;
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

    private CarOrder requireLoanOwnerOrder(Long ownerUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(ownerUserId, orderId);
        if (!PaymentType.LOAN.equals(order.getPaymentType())) {
            throw new ServiceException("全款订单不需要填写贷款申请信息");
        }
        return order;
    }

    private String normalizeType(PaymentType paymentType, String materialType) {
        String value = materialType == null ? "" : materialType.trim().toLowerCase();
        Set<String> allowed = isNonLoanPurchase(paymentType)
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
        validateFileSignature(file);
    }

    /** 扩展名仅用于接口白名单，文件头用于阻止把任意内容改名后作为贷款资料上传。 */
    private void validateFileSignature(MultipartFile file) {
        byte[] header = new byte[12];
        int length;
        try (InputStream input = file.getInputStream()) {
            length = input.read(header);
        } catch (IOException exception) {
            throw new ServiceException("读取贷款资料文件失败，请重新选择文件");
        }
        String fileName = file.getOriginalFilename();
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        boolean matches = switch (extension) {
            case "jpg", "jpeg" -> length >= 3 && (header[0] & 0xff) == 0xff
                && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff;
            case "png" -> length >= 8 && matches(header,
                new int[] {0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}, 0);
            case "webp" -> length >= 12 && matches(header, new int[] {0x52, 0x49, 0x46, 0x46}, 0)
                && matches(header, new int[] {0x57, 0x45, 0x42, 0x50}, 8);
            case "pdf" -> length >= 5 && matches(header, new int[] {0x25, 0x50, 0x44, 0x46, 0x2d}, 0);
            default -> false;
        };
        if (!matches) {
            throw new ServiceException("贷款资料文件内容与JPG、PNG、WebP或PDF格式不匹配");
        }
    }

    private boolean matches(byte[] source, int[] expected, int offset) {
        for (int index = 0; index < expected.length; index++) {
            if ((source[offset + index] & 0xff) != expected[index]) return false;
        }
        return true;
    }

    private void validateStoredFileName(String fileName) {
        validateStoredFile(fileName, null);
    }

    private void validateStoredFile(String fileName, Long fileSize) {
        if (fileSize != null && (fileSize <= 0 || fileSize > MAX_FILE_SIZE)) {
            throw new ServiceException(fileSize <= 0
                ? "请选择需要上传的资料文件" : "单个资料文件不能超过20MB");
        }
        String value = fileName == null ? "" : fileName.trim();
        if (value.isEmpty() || value.codePointCount(0, value.length()) > 128) {
            throw new ServiceException("资料文件名不能为空且不能超过128个字符");
        }
        int dot = value.lastIndexOf('.');
        String extension = dot < 0 ? "" : value.substring(dot + 1).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new ServiceException("贷款资料仅支持JPG、JPEG、PNG、WebP或PDF格式");
        }
    }

    private Set<String> requiredTypes(PaymentType paymentType) {
        return isNonLoanPurchase(paymentType) ? FULL_REQUIRED_TYPES : LOAN_REQUIRED_TYPES;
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
        if (isNonLoanPurchase(paymentType)) {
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

    /** 免费车与普通全款车共用非贷款购车资料清单和上传即通过规则。 */
    private boolean isNonLoanPurchase(PaymentType paymentType) {
        return PaymentType.FULL.equals(paymentType) || PaymentType.FREE_CAR.equals(paymentType);
    }

    private boolean isCurrent(CarFinanceMaterial material) {
        // 兼容迁移前构造的测试数据和极少数旧环境快照：空值按当前版本处理。
        return !Boolean.FALSE.equals(material.getIsCurrent());
    }

    private CarFinanceApplication findApplication(Long orderId) {
        return applicationMapper.selectOne(new LambdaQueryWrapper<CarFinanceApplication>()
            .eq(CarFinanceApplication::getOrderId, orderId).last("LIMIT 1"));
    }

    private Long applicationAmountSnapshot(CarOrderInfo info, CarFinanceCase financeCase) {
        Long amount = financeCase != null && financeCase.getApplicationAmountCents() != null
            ? financeCase.getApplicationAmountCents() : info == null ? null : info.getLoanAmountCents();
        if (amount == null || amount <= 0) throw new ServiceException("订单未生成有效的申请贷款金额");
        return amount;
    }

    private boolean isApplicationEditable(CarFinanceCase financeCase) {
        return financeCase == null || List.of("draft", "rejected").contains(financeCase.getStatus());
    }

    private void assertApplicationCompleted(Long orderId) {
        if (!isApplicationCompleted(orderId)) throw new ServiceException("请先完整填写贷款申请信息");
    }

    private boolean isApplicationCompleted(Long orderId) {
        CarFinanceApplication a = findApplication(orderId);
        if (a == null || a.getApplicationAmountCents() == null || a.getApplicationAmountCents() <= 0) return false;
        boolean base = hasText(a.getApplicantName()) && hasText(a.getApplicantPhone())
            && hasText(a.getApplicantIdCardNo()) && hasText(a.getEmployerName()) && hasText(a.getJobTitle())
            && hasText(a.getEmployerAddress()) && hasText(a.getEmployerPhone()) && hasText(a.getResidentialAddress())
            && hasText(a.getMaritalStatus()) && hasText(a.getEmergencyContactName())
            && hasText(a.getEmergencyContactRelation()) && hasText(a.getEmergencyContactPhone());
        return base && (!"married".equals(a.getMaritalStatus()) || (hasText(a.getSpouseName()) && hasText(a.getSpousePhone())));
    }

    private void applyApplication(CarFinanceApplication a, OwnerLoanApplicationSaveDTO source) {
        String marital = normalized(source.getMaritalStatus());
        String spouseName = normalized(source.getSpouseName());
        String spousePhone = normalized(source.getSpousePhone());
        if ("married".equals(marital) && (!hasText(spouseName) || !hasText(spousePhone))) {
            throw new ServiceException("已婚申请人必须填写配偶姓名和联系电话");
        }
        a.setApplicantName(normalized(source.getApplicantName()));
        a.setApplicantPhone(normalized(source.getApplicantPhone()));
        a.setApplicantIdCardNo(normalized(source.getApplicantIdCardNo()).toUpperCase(Locale.ROOT));
        a.setEmployerName(normalized(source.getEmployerName()));
        a.setJobTitle(normalized(source.getJobTitle()));
        a.setEmployerAddress(normalized(source.getEmployerAddress()));
        a.setEmployerPhone(normalized(source.getEmployerPhone()));
        a.setResidentialAddress(normalized(source.getResidentialAddress()));
        a.setMaritalStatus(marital);
        a.setSpouseName("married".equals(marital) ? spouseName : null);
        a.setSpousePhone("married".equals(marital) ? spousePhone : null);
        a.setEmergencyContactName(normalized(source.getEmergencyContactName()));
        a.setEmergencyContactRelation(normalized(source.getEmergencyContactRelation()));
        a.setEmergencyContactPhone(normalized(source.getEmergencyContactPhone()));
        a.setOtherInfo(normalized(source.getOtherInfo()));
    }

    /**
     * 这里与车主端使用同一套严格口径。姓名、地址等字段先完成空白归一化再校验，避免原始字符串
     * 通过注解后因首尾空格或连续空格产生不一致；身份证的末位校验码无法用普通正则可靠表达。
     */
    private void validateApplication(OwnerLoanApplicationSaveDTO source) {
        if (source == null) throw new ServiceException("贷款申请信息不能为空");
        validatePersonName(normalized(source.getApplicantName()), "本人姓名");
        validatePersonName(normalized(source.getEmergencyContactName()), "紧急联系人姓名");
        if (!MOBILE_PATTERN.matcher(value(source.getApplicantPhone())).matches()) {
            throw new ServiceException("本人联系电话格式不正确");
        }
        if (!MOBILE_PATTERN.matcher(value(source.getEmergencyContactPhone())).matches()) {
            throw new ServiceException("紧急联系人电话格式不正确");
        }
        if (!EMPLOYER_PHONE_PATTERN.matcher(value(source.getEmployerPhone())).matches()) {
            throw new ServiceException("单位电话格式不正确，支持手机号或区号-号码");
        }
        validateLengthRange(normalized(source.getEmployerName()), 1, 100, "工作单位长度必须为1至100个字符");
        validateLengthRange(normalized(source.getJobTitle()), 1, 50, "职位长度必须为1至50个字符");
        validateLengthRange(normalized(source.getEmployerAddress()), 5, 200, "单位地址长度必须为5至200个字符");
        validateLengthRange(normalized(source.getResidentialAddress()), 5, 200, "住宅地址长度必须为5至200个字符");
        validateLengthRange(normalized(source.getEmergencyContactRelation()), 2, 30,
            "与紧急联系人关系长度必须为2至30个字符");
        String otherInfo = normalized(source.getOtherInfo());
        if (otherInfo != null && otherInfo.codePointCount(0, otherInfo.length()) > 500) {
            throw new ServiceException("其他信息不能超过500个字符");
        }
        if (!isValidIdCardNo(normalized(source.getApplicantIdCardNo()))) {
            throw new ServiceException("身份证号码格式或校验码不正确");
        }
        String marital = normalized(source.getMaritalStatus());
        if (!List.of("unmarried", "married").contains(marital)) {
            throw new ServiceException("婚姻状态不正确");
        }
        if ("married".equals(marital)) {
            if (!hasText(source.getSpouseName()) || !hasText(source.getSpousePhone())) {
                throw new ServiceException("已婚申请人必须填写配偶姓名和联系电话");
            }
            validatePersonName(normalized(source.getSpouseName()), "配偶姓名");
            if (!MOBILE_PATTERN.matcher(value(source.getSpousePhone())).matches()) {
                throw new ServiceException("配偶电话格式不正确");
            }
        }
    }

    private void validatePersonName(String name, String label) {
        if (name == null || !PERSON_NAME_PATTERN.matcher(name).matches()) {
            throw new ServiceException(label + "只能包含中文、英文、空格和间隔号，长度为2至50个字符");
        }
    }

    private void validateLengthRange(String text, int minimum, int maximum, String message) {
        if (text == null) {
            throw new ServiceException(message);
        }
        int length = text.codePointCount(0, text.length());
        if (length < minimum || length > maximum) throw new ServiceException(message);
    }

    private boolean isValidIdCardNo(String source) {
        String idCardNo = value(source).toUpperCase(Locale.ROOT);
        if (idCardNo.matches("^\\d{15}$")) return true;
        if (!idCardNo.matches("^\\d{17}[0-9X]$")) return false;
        int[] weights = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
        char[] codes = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};
        int sum = 0;
        for (int index = 0; index < 17; index++) {
            sum += Character.digit(idCardNo.charAt(index), 10) * weights[index];
        }
        return codes[sum % 11] == idCardNo.charAt(17);
    }

    private String normalized(String value) { return value == null ? null : value.trim().replaceAll("\\s+", " "); }
    private String value(String text) { return text == null ? "" : text.trim(); }
    private boolean hasText(String value) { return value != null && !value.trim().isEmpty(); }

    private Long resolveOrderOwnerUserId(CarOrder order) {
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private record Replacement(String materialType, String materialName, CarFinanceMaterial oldMaterial) {
    }
}
