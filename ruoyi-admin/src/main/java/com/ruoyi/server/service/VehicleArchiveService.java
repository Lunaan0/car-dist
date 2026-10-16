package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.CarFinanceApprovalRecord;
import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarFinanceMaterial;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderDelivery;
import com.ruoyi.server.entity.domain.CarOrderDeliveryMaterial;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.CarOrderLicenseEvent;
import com.ruoyi.server.entity.domain.CarOrderLicenseMaterial;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.CarVehicle;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.CarOrderLicenseMaterialSaveDTO;
import com.ruoyi.server.entity.dto.OrderPageDTO;
import com.ruoyi.server.entity.dto.VehicleArchivePageDTO;
import com.ruoyi.server.entity.vo.OrderManagePageVo;
import com.ruoyi.server.entity.vo.VehicleArchiveCategoryVO;
import com.ruoyi.server.entity.vo.VehicleArchiveDetailVO;
import com.ruoyi.server.entity.vo.VehicleArchiveFileVO;
import com.ruoyi.server.entity.vo.VehicleArchiveListItemVO;
import com.ruoyi.server.entity.vo.VehicleArchiveUrlVO;
import com.ruoyi.server.enums.ContractBizType;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.VehicleArchiveCategory;
import com.ruoyi.server.mapper.CarFinanceApprovalRecordMapper;
import com.ruoyi.server.mapper.CarFinanceCaseMapper;
import com.ruoyi.server.mapper.CarFinanceMaterialMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarOrderDeliveryMapper;
import com.ruoyi.server.mapper.CarOrderDeliveryMaterialMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderLicenseEventMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMaterialMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.CarVehicleMapper;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.service.impl.CarOrderLicenseServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 聚合现有业务附件形成一车一档，并集中执行 sourceKey 反查与访问控制。 */
@Service
@RequiredArgsConstructor
public class VehicleArchiveService {
    public static final String PERMISSION_LIST = "dist:vehicle-archive:list";
    public static final String PERMISSION_QUERY = "dist:vehicle-archive:query";
    public static final String PERMISSION_DOWNLOAD = "dist:vehicle-archive:download";
    public static final String PERMISSION_INVOICE_UPLOAD =
        CarOrderLicenseServiceImpl.PURCHASE_INVOICE_UPLOAD_PERMISSION;

    private static final String STATUS_MISSING = "MISSING";
    private static final String STATUS_AVAILABLE = "AVAILABLE";
    private static final String STATUS_PENDING_REVIEW = "PENDING_REVIEW";
    private static final String STATUS_REJECTED = "REJECTED";

    private final DistOrderMapper orderMapper;
    private final IDistUserService distUserService;
    private final CarOrderInfoMapper orderInfoMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final CarFinanceCaseMapper financeCaseMapper;
    private final CarFinanceMaterialMapper financeMaterialMapper;
    private final CarFinanceApprovalRecordMapper financeApprovalRecordMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final CarOrderLicenseMapper licenseMapper;
    private final CarOrderLicenseMaterialMapper licenseMaterialMapper;
    private final CarOrderLicenseEventMapper licenseEventMapper;
    private final CarOrderDeliveryMapper deliveryMapper;
    private final CarOrderDeliveryMaterialMapper deliveryMaterialMapper;
    private final CarVariantMapper variantMapper;
    private final CarModelMapper modelMapper;
    private final CarVehicleMapper vehicleMapper;
    private final IOrderService orderService;
    private final ICarOrderLicenseService licenseService;
    private final PurchaseInvoiceEligibilityService invoiceEligibilityService;
    private final IBusinessOutboxService outboxService;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties storageProperties;
    private final ObjectMapper objectMapper;

    public IPage<VehicleArchiveListItemVO> list(VehicleArchivePageDTO query) {
        VehicleArchivePageDTO effective = query == null ? new VehicleArchivePageDTO() : query;
        OrderPageDTO orderQuery = new OrderPageDTO();
        orderQuery.setPageNum(effective.getPageNum());
        orderQuery.setPageSize(effective.getPageSize());
        orderQuery.setOrderNo(trim(effective.getOrderNo()));
        orderQuery.setOrderTypes(List.of("new_car", "used_car"));
        orderQuery.setOrderStatus(trim(effective.getOrderStatus()));
        orderQuery.setCustomerName(trim(effective.getCustomerName()));
        orderQuery.setCustomerPhone(trim(effective.getCustomerPhone()));
        IPage<OrderManagePageVo> orders = orderService.listPage(orderQuery);
        Page<VehicleArchiveListItemVO> result = new Page<>(orders.getCurrent(), orders.getSize(), orders.getTotal());
        List<VehicleArchiveListItemVO> records = new ArrayList<>();
        for (OrderManagePageVo order : orders.getRecords()) {
            ArchiveBuildResult archive = buildArchive(requireOrder(order.getId()), false);
            VehicleArchiveListItemVO item = new VehicleArchiveListItemVO();
            item.setId(order.getId());
            item.setOrderId(order.getId());
            item.setOrderNo(order.getOrderNo());
            item.setCustomerName(order.getCustomerName());
            item.setCustomerPhone(order.getCustomerPhone());
            item.setPaymentType(order.getPaymentType());
            item.setOrderStatus(order.getOrderStatus());
            item.setOrderStatusName(orderStatusName(order.getOrderStatus()));
            item.setPurchaseStage(order.getPurchaseStage());
            item.setCreateTime(order.getCreateTime());
            item.setTotalCategoryCount(VehicleArchiveCategory.ORDERED.size());
            item.setArchivedCategoryCount((int) archive.detail().getCategories().stream()
                .filter(category -> !STATUS_MISSING.equals(category.getStatus())).count());
            fillVehicleSnapshot(item, order.getId());
            records.add(item);
        }
        result.setRecords(records);
        return result;
    }

    public VehicleArchiveDetailVO getAdminDetail(Long orderId) {
        CarOrder order = requireOrder(orderId);
        VehicleArchiveDetailVO detail = buildArchive(order, false).detail();
        detail.setOrder(orderService.getAdminDetail(orderId));
        detail.setInvoiceEligibility(invoiceEligibilityService.evaluate(orderId));
        latestFinanceCase(orderId).ifPresent(financeCase -> detail.setFinanceFundedTime(financeCase.getFundedTime()));
        return detail;
    }

    public VehicleArchiveDetailVO getAppDetail(Long distUserId, Long orderId) {
        CarOrder order = requireOwnerOrder(distUserId, orderId);
        VehicleArchiveDetailVO detail = buildArchive(order, true).detail();
        detail.setOrder(orderService.getAppDetail(distUserId, orderId));
        return detail;
    }

    /** 门店只读取所属门店订单的业务资料子集，复用客户可见目录以排除金融、审批和抵押附件。 */
    public VehicleArchiveDetailVO getStoreDetail(Long storeUserId, Long orderId) {
        CarOrder order = requireStoreOrder(storeUserId, orderId);
        return buildArchive(order, true).detail();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long uploadPurchaseInvoice(Long orderId, MultipartFile file) {
        assertInvoiceUploadPermission();
        orderService.assertAdminOrderAccessible(orderId, PERMISSION_INVOICE_UPLOAD);
        if (file == null || file.isEmpty()) throw new ServiceException("请选择购车发票文件");
        invoiceEligibilityService.assertEligible(orderId);
        CarOrder order = requireOrder(orderId);
        CarOrderLicense license = ensureLicense(order);
        ObjectStorageUploadVo upload = null;
        try {
            upload = objectStorageService.upload(file, "license/" + license.getId() + "/material",
                ObjectStorageAccessPolicy.PRIVATE);
            CarOrderLicenseMaterialSaveDTO dto = new CarOrderLicenseMaterialSaveDTO();
            dto.setMaterialType(VehicleArchiveCategory.PURCHASE_INVOICE.name());
            dto.setFileName(StringUtils.hasText(file.getOriginalFilename())
                ? file.getOriginalFilename() : upload.getOriginalFilename());
            dto.setObjectKey(upload.getObjectKey());
            dto.setContentType(upload.getContentType());
            dto.setFileSize(upload.getSize());
            Long materialId = licenseService.addMaterial(license.getId(), dto);
            orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, orderId)
                .isNotNull(CarOrder::getFinalPaymentPaidTime)
                .isNull(CarOrder::getDeliveredTime)
                .set(CarOrder::getPurchaseStage, "wait_temp_plate"));
            return materialId;
        } catch (RuntimeException exception) {
            if (upload != null && StringUtils.hasText(upload.getObjectKey())) {
                try {
                    objectStorageService.delete(upload.getBucket(), upload.getObjectKey());
                } catch (RuntimeException ignored) {
                    // 主业务异常优先返回；孤儿对象由对象存储巡检按无引用键清理。
                }
            }
            throw exception;
        }
    }

    public VehicleArchiveUrlVO previewAdmin(Long orderId, String sourceKey) {
        return presign(resolveSource(requireOrder(orderId), sourceKey, false), false);
    }

    public VehicleArchiveUrlVO downloadAdmin(Long orderId, String sourceKey) {
        return presign(resolveSource(requireOrder(orderId), sourceKey, false), true);
    }

    public VehicleArchiveUrlVO previewApp(Long distUserId, Long orderId, String sourceKey) {
        return presign(resolveSource(requireOwnerOrder(distUserId, orderId), sourceKey, true), false);
    }

    /** 车主端通过业务服务域名读取附件，避免手机直接访问 RustFS 内网地址。 */
    public TemporaryArchiveFile downloadAppArchiveFile(Long distUserId, Long orderId, String sourceKey) {
        StoredFile file = resolveSource(requireOwnerOrder(distUserId, orderId), sourceKey, true);
        Path temporaryFile = objectStorageService.downloadPrivateObjectToTemporaryFile(
            file.bucket(), file.objectKey());
        return new TemporaryArchiveFile(temporaryFile, file.fileName(), file.contentType());
    }

    public VehicleArchiveUrlVO previewStore(Long storeUserId, Long orderId, String sourceKey) {
        return presign(resolveSource(requireStoreOrder(storeUserId, orderId), sourceKey, true), false);
    }

    /**
     * 门店 App 通过业务服务域名预览私有附件，避免把 RustFS 内网地址交给手机端。
     * sourceKey 仍在服务端反查，不能由客户端直接指定 bucket 或对象键。
     */
    public TemporaryArchiveFile downloadStorePreviewFile(Long storeUserId, Long orderId, String sourceKey) {
        StoredFile file = resolveSource(requireStoreOrder(storeUserId, orderId), sourceKey, true);
        if (!file.previewable()) {
            throw new ServiceException("当前档案格式暂不支持预览");
        }
        Path temporaryFile = objectStorageService.downloadPrivateObjectToTemporaryFile(
            file.bucket(), file.objectKey());
        return new TemporaryArchiveFile(temporaryFile, file.fileName(), file.contentType());
    }

    private CarOrder requireStoreOrder(Long storeUserId, Long orderId) {
        DistUser user = distUserService.getById(storeUserId);
        CarOrder order = orderMapper.selectById(orderId);
        if (user == null || user.getStoreId() == null || Boolean.TRUE.equals(user.getStatus())
            || order == null || !Objects.equals(user.getStoreId(), order.getStoreId())) {
            throw new ServiceException("无权查看当前门店订单的车辆档案");
        }
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("当前订单没有车辆档案");
        }
        return order;
    }

    private VehicleArchiveUrlVO presign(StoredFile file, boolean download) {
        String url = download
            ? objectStorageService.createPresignedDownloadUrl(file.bucket(), file.objectKey(), file.fileName())
            : objectStorageService.createPresignedPreviewUrl(file.bucket(), file.objectKey());
        return new VehicleArchiveUrlVO(url,
            LocalDateTime.now().plusSeconds(storageProperties.getPresignGetExpireSeconds()));
    }

    private StoredFile resolveSource(CarOrder order, String sourceKey, boolean customerMode) {
        String normalized = trim(sourceKey);
        if (normalized == null) throw new ServiceException("档案附件标识不能为空");
        StoredFile source = buildArchive(order, customerMode).sources().get(normalized);
        if (source == null) {
            throw new ServiceException("档案附件不存在或无权访问");
        }
        return source;
    }

    private ArchiveBuildResult buildArchive(CarOrder order, boolean customerMode) {
        EnumMap<VehicleArchiveCategory, CategoryAccumulator> categories = new EnumMap<>(VehicleArchiveCategory.class);
        Map<String, StoredFile> sources = new HashMap<>();
        for (VehicleArchiveCategory category : VehicleArchiveCategory.ORDERED) {
            if (!customerMode || category.isCustomerVisible()) {
                categories.put(category, new CategoryAccumulator(category));
            }
        }
        addContracts(order.getId(), categories, sources);
        addFinance(order.getId(), categories, sources);
        addInsurance(order.getId(), categories, sources);
        addLicense(order.getId(), categories, sources);
        addDelivery(order.getId(), customerMode, categories, sources);

        VehicleArchiveDetailVO detail = new VehicleArchiveDetailVO();
        for (VehicleArchiveCategory category : VehicleArchiveCategory.ORDERED) {
            CategoryAccumulator accumulator = categories.get(category);
            if (accumulator != null) detail.getCategories().add(accumulator.toVo());
        }
        return new ArchiveBuildResult(detail, sources);
    }

    private void addContracts(Long orderId, Map<VehicleArchiveCategory, CategoryAccumulator> categories,
                              Map<String, StoredFile> sources) {
        CategoryAccumulator category = categories.get(VehicleArchiveCategory.PURCHASE_CONTRACT);
        if (category == null) return;
        List<DistContractSignRecord> records = contractMapper.selectList(
            new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getBizType, ContractBizType.CAR_ORDER)
                .eq(DistContractSignRecord::getBizId, orderId)
                .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
                .orderByDesc(DistContractSignRecord::getId));
        for (DistContractSignRecord record : records) {
            if (StringUtils.hasText(record.getArchiveObjectKey())) {
                String fileName = firstText(record.getArchiveFileName(), record.getContractTitle(), "购车合同");
                addFile(category, sources, "CONTRACT/" + record.getId(), record.getArchiveBucket(),
                    record.getArchiveObjectKey(), fileName, null, null, "ARCHIVED", record.getArchivedAt());
            }
        }
    }

    private void addFinance(Long orderId, Map<VehicleArchiveCategory, CategoryAccumulator> categories,
                            Map<String, StoredFile> sources) {
        CategoryAccumulator materialCategory = categories.get(VehicleArchiveCategory.FINANCE_MATERIAL);
        CategoryAccumulator approvalCategory = categories.get(VehicleArchiveCategory.APPROVAL_MATERIAL);
        if (materialCategory == null && approvalCategory == null) return;
        List<CarFinanceCase> cases = financeCaseMapper.selectList(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId).orderByDesc(CarFinanceCase::getId));
        if (cases.isEmpty()) return;
        List<Long> caseIds = cases.stream().map(CarFinanceCase::getId).toList();
        if (materialCategory != null) {
            List<CarFinanceMaterial> materials = financeMaterialMapper.selectList(
                new LambdaQueryWrapper<CarFinanceMaterial>()
                    .in(CarFinanceMaterial::getFinanceCaseId, caseIds)
                    .orderByDesc(CarFinanceMaterial::getId));
            for (CarFinanceMaterial material : materials) {
                addFile(materialCategory, sources, "FINANCE_MATERIAL/" + material.getId(), null,
                    material.getObjectKey(), material.getFileName(), null, null, material.getReviewStatus(),
                    material.getCreateTime());
            }
        }
        if (approvalCategory != null) {
            long count = financeApprovalRecordMapper.selectCount(new LambdaQueryWrapper<CarFinanceApprovalRecord>()
                .in(CarFinanceApprovalRecord::getFinanceCaseId, caseIds));
            approvalCategory.businessAvailable = count > 0;
        }
    }

    private void addInsurance(Long orderId, Map<VehicleArchiveCategory, CategoryAccumulator> categories,
                              Map<String, StoredFile> sources) {
        CategoryAccumulator category = categories.get(VehicleArchiveCategory.INSURANCE_POLICY);
        if (category == null) return;
        List<CarInsurancePolicy> policies = insurancePolicyMapper.selectList(
            new LambdaQueryWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getOrderId, orderId)
                .orderByDesc(CarInsurancePolicy::getId));
        for (CarInsurancePolicy policy : policies) {
            List<Map<String, Object>> materials = readMaterialJson(policy.getMaterialJson());
            for (int index = 0; index < materials.size(); index++) {
                Map<String, Object> material = materials.get(index);
                String objectKey = textValue(material.get("objectKey"));
                addFile(category, sources, "INSURANCE/" + policy.getId() + "/" + index, null, objectKey,
                    textValue(material.get("fileName")), null, null, policy.getStatus(), policy.getCreateTime());
            }
        }
    }

    private void addLicense(Long orderId, Map<VehicleArchiveCategory, CategoryAccumulator> categories,
                            Map<String, StoredFile> sources) {
        CarOrderLicense license = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId).last("LIMIT 1"));
        if (license == null) return;
        List<CarOrderLicenseMaterial> materials = licenseMaterialMapper.selectList(
            new LambdaQueryWrapper<CarOrderLicenseMaterial>()
                .eq(CarOrderLicenseMaterial::getLicenseId, license.getId())
                .orderByDesc(CarOrderLicenseMaterial::getId));
        for (CarOrderLicenseMaterial material : materials) {
            VehicleArchiveCategory target = switch (material.getMaterialType()) {
                case "PURCHASE_INVOICE" -> VehicleArchiveCategory.PURCHASE_INVOICE;
                case "VEHICLE_CERTIFICATE" -> VehicleArchiveCategory.VEHICLE_CERTIFICATE;
                case "ENVIRONMENTAL_LIST" -> VehicleArchiveCategory.ENVIRONMENTAL_LIST;
                case "COMPULSORY_INSURANCE", "COMMERCIAL_INSURANCE", "PERSONAL_ACCIDENT_INSURANCE" ->
                    VehicleArchiveCategory.INSURANCE_POLICY;
                default -> null;
            };
            CategoryAccumulator category = target == null ? null : categories.get(target);
            if (category != null) {
                addFile(category, sources, "LICENSE_MATERIAL/" + material.getId(), null, material.getObjectKey(),
                    material.getFileName(), material.getContentType(), material.getFileSize(),
                    material.getReviewStatus(), material.getCreateTime());
            }
        }
        addLicenseField(categories.get(VehicleArchiveCategory.TEMP_PLATE), sources, license, "TEMP_PLATE",
            license.getTempPlateObjectKey(), "临牌凭证", license.getTempPlateReviewStatus(), license.getTempPlateReviewedTime());
        CategoryAccumulator formalPlate = categories.get(VehicleArchiveCategory.FORMAL_PLATE);
        if (formalPlate != null) formalPlate.businessAvailable = StringUtils.hasText(license.getPlateNo());
        addLicenseField(categories.get(VehicleArchiveCategory.DRIVING_LICENSE), sources, license, "DRIVING_LICENSE",
            license.getDrivingLicenseObjectKey(), "行驶证", "ARCHIVED", license.getArchiveTime());
        addLicenseField(categories.get(VehicleArchiveCategory.REGISTRATION_CERTIFICATE), sources, license,
            "REGISTRATION_CERTIFICATE", license.getFormalRegistrationCertificateObjectKey(), "机动车登记证书（绿本）",
            "ARCHIVED", license.getArchiveTime());
        addLicenseField(categories.get(VehicleArchiveCategory.REGISTRATION_CERTIFICATE), sources, license,
            "REGISTRATION_ARCHIVE", license.getRegistrationArchiveObjectKey(), "车辆登记归档资料", "ARCHIVED",
            license.getArchiveTime());
        addLicenseField(categories.get(VehicleArchiveCategory.MORTGAGE_CERTIFICATE), sources, license,
            "MORTGAGE_CERTIFICATE", license.getMortgageCertificateObjectKey(), "抵押凭证", license.getMortgageStatus(),
            license.getMortgageCompletedTime());
    }

    private void addDelivery(Long orderId, boolean customerMode,
                             Map<VehicleArchiveCategory, CategoryAccumulator> categories,
                             Map<String, StoredFile> sources) {
        List<CarOrderDelivery> deliveries = deliveryMapper.selectList(new LambdaQueryWrapper<CarOrderDelivery>()
            .eq(CarOrderDelivery::getOrderId, orderId).orderByDesc(CarOrderDelivery::getRevisionNo)
            .orderByDesc(CarOrderDelivery::getId));
        if (deliveries.isEmpty()) return;
        Map<Long, CarOrderDelivery> deliveryById = new LinkedHashMap<>();
        for (CarOrderDelivery delivery : deliveries) deliveryById.put(delivery.getId(), delivery);
        List<CarOrderDeliveryMaterial> materials = deliveryMaterialMapper.selectList(
            new LambdaQueryWrapper<CarOrderDeliveryMaterial>()
                .in(CarOrderDeliveryMaterial::getDeliveryId, deliveryById.keySet())
                .orderByAsc(CarOrderDeliveryMaterial::getSortOrder)
                .orderByAsc(CarOrderDeliveryMaterial::getId));
        for (CarOrderDeliveryMaterial material : materials) {
            if (customerMode && !Boolean.TRUE.equals(material.getVisibleToCustomer())) continue;
            VehicleArchiveCategory target = switch (material.getMaterialType()) {
                case "PHOTO" -> VehicleArchiveCategory.DELIVERY_PHOTO;
                case "VIDEO" -> VehicleArchiveCategory.DELIVERY_VIDEO;
                case "CONFIRMATION" -> VehicleArchiveCategory.DELIVERY_CONFIRMATION;
                default -> null;
            };
            CategoryAccumulator category = target == null ? null : categories.get(target);
            if (category == null) continue;
            CarOrderDelivery delivery = deliveryById.get(material.getDeliveryId());
            addFile(category, sources, "DELIVERY_MATERIAL/" + material.getId(), null, material.getObjectKey(),
                material.getFileName(), material.getContentType(), material.getFileSize(),
                delivery == null ? null : delivery.getStatus(), material.getCreateTime());
        }
    }

    private void addLicenseField(CategoryAccumulator category, Map<String, StoredFile> sources,
                                 CarOrderLicense license, String field, String objectKey, String label,
                                 String reviewStatus, LocalDateTime createdTime) {
        if (category == null || !StringUtils.hasText(objectKey)) return;
        addFile(category, sources, "LICENSE_FIELD/" + license.getId() + "/" + field, null, objectKey,
            label + extension(objectKey), null, null, reviewStatus, createdTime);
    }

    private void addFile(CategoryAccumulator category, Map<String, StoredFile> sources, String sourceKey,
                         String bucket, String objectKey, String fileName, String contentType, Long fileSize,
                         String reviewStatus, Object createdTime) {
        if (category == null || !StringUtils.hasText(objectKey)) return;
        String identity = firstText(bucket, "") + "\n" + objectKey.trim();
        if (!category.objectIdentities.add(identity)) return;
        String resolvedName = firstText(fileName, fileNameFromKey(objectKey), "档案附件");
        String resolvedContentType = firstText(contentType, detectContentType(resolvedName), detectContentType(objectKey));
        VehicleArchiveFileVO file = new VehicleArchiveFileVO();
        file.setSourceKey(sourceKey);
        file.setFileName(resolvedName);
        file.setContentType(resolvedContentType);
        file.setFileSize(fileSize);
        file.setReviewStatus(reviewStatus);
        file.setReviewStatusName(reviewStatusName(reviewStatus));
        file.setCreatedTime(toLocalDateTime(createdTime));
        file.setCustomerVisible(category.category.isCustomerVisible());
        file.setPreviewable(isPreviewable(resolvedContentType, resolvedName));
        file.setDownloadable(true);
        category.files.add(file);
        sources.put(sourceKey, new StoredFile(
            firstText(bucket, storageProperties.getPrivateBucket()), objectKey.trim(), resolvedName,
            resolvedContentType, file.isPreviewable()));
    }

    private CarOrderLicense ensureLicense(CarOrder order) {
        CarOrderLicense existing = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, order.getId()).last("LIMIT 1"));
        if (existing != null) return existing;
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        if (info == null || info.getVehicleId() == null || !validVin(info.getVin())) {
            throw new ServiceException("订单尚未锁定具有有效VIN的实车，不能归档购车发票");
        }
        CarVehicle vehicle = vehicleMapper.selectById(info.getVehicleId());
        if (vehicle == null || !Objects.equals(vehicle.getLockedOrderId(), order.getId())
            || !info.getVin().equalsIgnoreCase(trim(vehicle.getVin()))) {
            throw new ServiceException("订单实车锁定或VIN快照不一致，不能归档购车发票");
        }
        CarOrderLicense license = new CarOrderLicense();
        license.setOrderId(order.getId());
        license.setVehicleId(info.getVehicleId());
        license.setVin(info.getVin().trim().toUpperCase());
        license.setLicenseStatus("PENDING_MATERIAL");
        license.setMaterialStatus("PENDING_MATERIAL");
        license.setHandlerSysUserId(order.getHandlerSysUserId() == null
            ? SecurityUtils.getUserId() : order.getHandlerSysUserId());
        license.setCreateBy(SecurityUtils.getUsername());
        try {
            if (licenseMapper.insert(license) != 1) throw new ServiceException("创建牌证工单失败");
        } catch (DuplicateKeyException exception) {
            CarOrderLicense concurrent = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
                .eq(CarOrderLicense::getOrderId, order.getId()).last("LIMIT 1"));
            if (concurrent == null) throw exception;
            return concurrent;
        }
        CarOrderLicenseEvent event = new CarOrderLicenseEvent();
        event.setLicenseId(license.getId());
        event.setEventType("CREATE");
        event.setToStatus("PENDING_MATERIAL");
        event.setEventContent("金融部上传购车发票时自动创建牌证工单");
        event.setOperatorName(SecurityUtils.getUsername());
        event.setCreateBy(SecurityUtils.getUsername());
        licenseEventMapper.insert(event);
        outboxService.append("car_order", order.getId(), "LICENSE_PROCESSING",
            "LICENSE_PROCESSING:" + order.getId(),
            Map.of("orderId", order.getId(), "licenseId", license.getId()));
        return license;
    }

    private void assertInvoiceUploadPermission() {
        if (!SecurityUtils.isAdmin() && !SecurityUtils.hasPermi(PERMISSION_INVOICE_UPLOAD)) {
            throw new ServiceException("无购车发票上传权限");
        }
    }

    private CarOrder requireOwnerOrder(Long distUserId, Long orderId) {
        if (distUserId == null) throw new ServiceException("请先登录");
        CarOrder order = orderMapper.selectById(orderId);
        Long ownerId = order == null ? null
            : (order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId());
        if (order == null || !Objects.equals(ownerId, distUserId)) {
            throw new ServiceException("订单不存在或无权访问车辆档案");
        }
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) {
            throw new ServiceException("当前订单没有车辆档案");
        }
        return order;
    }

    private CarOrder requireOrder(Long orderId) {
        if (orderId == null) throw new ServiceException("购车订单ID不能为空");
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        if (!List.of("new_car", "used_car").contains(order.getOrderType())) throw new ServiceException("当前订单没有车辆档案");
        return order;
    }

    private java.util.Optional<CarFinanceCase> latestFinanceCase(Long orderId) {
        return java.util.Optional.ofNullable(financeCaseMapper.selectOne(
            new LambdaQueryWrapper<CarFinanceCase>().eq(CarFinanceCase::getOrderId, orderId)
                .orderByDesc(CarFinanceCase::getId).last("LIMIT 1")));
    }

    private void fillVehicleSnapshot(VehicleArchiveListItemVO item, Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null) return;
        item.setVin(info.getVin());
        CarVariant variant = info.getVariantId() == null ? null : variantMapper.selectById(info.getVariantId());
        CarModel model = variant == null || variant.getModelId() == null ? null : modelMapper.selectById(variant.getModelId());
        if (model != null && variant != null && StringUtils.hasText(variant.getName())) {
            item.setVehicleModelName(model.getName() + " / " + variant.getName());
        } else if (model != null) {
            item.setVehicleModelName(model.getName());
        } else if (variant != null) {
            item.setVehicleModelName(variant.getName());
        }
    }

    private List<Map<String, Object>> readMaterialJson(String json) {
        if (!StringUtils.hasText(json)) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() { });
        } catch (Exception exception) {
            return List.of();
        }
    }

    private String detectContentType(String fileName) {
        if (!StringUtils.hasText(fileName)) return null;
        return MediaTypeFactory.getMediaType(fileName).map(MediaType::toString).orElse(null);
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) return dateTime;
        if (value instanceof java.util.Date date) {
            return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        }
        return null;
    }

    private boolean isPreviewable(String contentType, String fileName) {
        if (StringUtils.hasText(contentType)
            && (contentType.startsWith("image/") || contentType.startsWith("video/")
                || MediaType.APPLICATION_PDF_VALUE.equalsIgnoreCase(contentType)
                || MediaType.TEXT_PLAIN_VALUE.equalsIgnoreCase(contentType)
                || isOfficeDocumentContentType(contentType))) return true;
        String lower = firstText(fileName, "").toLowerCase();
        return lower.endsWith(".pdf") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
            || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".mp4")
            || lower.endsWith(".txt") || lower.endsWith(".doc") || lower.endsWith(".docx")
            || lower.endsWith(".xls") || lower.endsWith(".xlsx")
            || lower.endsWith(".ppt") || lower.endsWith(".pptx");
    }

    private boolean isOfficeDocumentContentType(String contentType) {
        return "application/msword".equalsIgnoreCase(contentType)
            || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equalsIgnoreCase(contentType)
            || "application/vnd.ms-excel".equalsIgnoreCase(contentType)
            || "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet".equalsIgnoreCase(contentType)
            || "application/vnd.ms-powerpoint".equalsIgnoreCase(contentType)
            || "application/vnd.openxmlformats-officedocument.presentationml.presentation".equalsIgnoreCase(contentType);
    }

    private String fileNameFromKey(String objectKey) {
        if (!StringUtils.hasText(objectKey)) return null;
        int index = objectKey.lastIndexOf('/');
        return index >= 0 && index < objectKey.length() - 1 ? objectKey.substring(index + 1) : objectKey;
    }

    private String extension(String objectKey) {
        String fileName = fileNameFromKey(objectKey);
        if (fileName == null) return "";
        int index = fileName.lastIndexOf('.');
        return index >= 0 && index < fileName.length() - 1 ? fileName.substring(index) : "";
    }

    private boolean validVin(String vin) {
        return StringUtils.hasText(vin) && vin.trim().toUpperCase().matches("[A-HJ-NPR-Z0-9]{17}");
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /** 车辆档案接口统一返回订单状态中文文案，避免客户端直接展示业务编码。 */
    private String orderStatusName(String status) {
        CarOrderStatus resolved = CarOrderStatus.fromCode(status);
        return resolved == null ? (StringUtils.hasText(status) ? "未知状态" : null) : resolved.getMessage();
    }

    /** 兼容审核编码及历史“已归档”编码，统一输出中文审核状态。 */
    private String reviewStatusName(String status) {
        if (!StringUtils.hasText(status)) return "已归档";
        return switch (status.trim().toUpperCase()) {
            case "APPROVED" -> "已通过";
            case "PENDING", "PENDING_REVIEW" -> "待审核";
            case "REJECTED" -> "已驳回";
            case "ARCHIVED", "READY", "AVAILABLE" -> "已归档";
            default -> "未知状态";
        };
    }

    private String textValue(Object value) {
        return value == null ? null : trim(String.valueOf(value));
    }

    private String firstText(String... values) {
        for (String value : values) if (StringUtils.hasText(value)) return value.trim();
        return null;
    }

    private static final class CategoryAccumulator {
        private final VehicleArchiveCategory category;
        private final List<VehicleArchiveFileVO> files = new ArrayList<>();
        private final Set<String> objectIdentities = new HashSet<>();
        private boolean businessAvailable;

        private CategoryAccumulator(VehicleArchiveCategory category) {
            this.category = category;
        }

        private VehicleArchiveCategoryVO toVo() {
            VehicleArchiveCategoryVO result = new VehicleArchiveCategoryVO();
            result.setCode(category.name());
            result.setName(category.getDisplayName());
            result.setCustomerVisible(category.isCustomerVisible());
            result.setFiles(new ArrayList<>(files));
            if (files.isEmpty()) {
                result.setStatus(businessAvailable ? STATUS_AVAILABLE : STATUS_MISSING);
            } else if (files.stream().allMatch(file -> "REJECTED".equalsIgnoreCase(file.getReviewStatus()))) {
                result.setStatus(STATUS_REJECTED);
            } else if (files.stream().anyMatch(file -> "PENDING".equalsIgnoreCase(file.getReviewStatus()))) {
                result.setStatus(STATUS_PENDING_REVIEW);
            } else {
                result.setStatus(STATUS_AVAILABLE);
            }
            return result;
        }
    }

    public record TemporaryArchiveFile(Path path, String fileName, String contentType) { }
    private record StoredFile(String bucket, String objectKey, String fileName, String contentType,
                              boolean previewable) { }
    private record ArchiveBuildResult(VehicleArchiveDetailVO detail, Map<String, StoredFile> sources) { }
}
