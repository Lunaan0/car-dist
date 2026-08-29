package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.CarOrderLicenseEvent;
import com.ruoyi.backend.entity.dto.OwnerLicensePreferenceDTO;
import com.ruoyi.backend.entity.vo.OwnerLicenseApplicationVO;
import com.ruoyi.backend.mapper.CarOrderLicenseEventMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;

/** 车主侧临牌办理方式、临牌和正式双证提交服务。 */
@Service
@RequiredArgsConstructor
public class OwnerLicenseApplicationService {
    public static final String ARCHIVE_MATERIAL_DRIVING_LICENSE = "DRIVING_LICENSE";
    public static final String ARCHIVE_MATERIAL_REGISTRATION_CERTIFICATE = "REGISTRATION_CERTIFICATE";
    /** 旧客户端兼容值，入库时统一映射为机动车登记证书。 */
    public static final String ARCHIVE_MATERIAL_REGISTRATION_ARCHIVE = "REGISTRATION_ARCHIVE";

    private static final Set<String> EDITABLE_STATUSES = Set.of(
        "PENDING_MATERIAL", "MATERIAL_REVIEW", "MATERIAL_REJECTED", "TEMP_PLATE_PENDING", "TEMP_PLATE_REVIEW");

    private static final Set<String> FORMAL_DOCUMENT_STATUSES = Set.of(
        "FORMAL_DOC_PENDING", "FORMAL_DOC_REJECTED", "FORMAL_DOC_REVIEW", "SELECTED");

    private final DistOrderMapper orderMapper;
    private final CarOrderLicenseMapper licenseMapper;
    private final CarOrderLicenseEventMapper eventMapper;
    private final OrderDepartmentTaskService orderDepartmentTaskService;

    public OwnerLicenseApplicationVO get(Long ownerUserId, Long orderId) {
        requireOwnerOrder(ownerUserId, orderId);
        CarOrderLicense license = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId).last("limit 1"));
        if (license == null) {
            OwnerLicenseApplicationVO result = new OwnerLicenseApplicationVO();
            result.setOrderId(orderId);
            result.setLicenseStatus("NOT_CREATED");
            return result;
        }
        return toVo(license);
    }

    @Transactional(rollbackFor = Exception.class)
    public OwnerLicenseApplicationVO savePreference(Long ownerUserId, Long orderId, OwnerLicensePreferenceDTO dto) {
        CarOrderLicense license = requireOwnerLicense(ownerUserId, orderId);
        if (!EDITABLE_STATUSES.contains(license.getLicenseStatus())) {
            throw new ServiceException("当前牌证状态不能修改办理方式");
        }
        String mode = dto.getHandlingMode().trim().toUpperCase();
        if (!Set.of("DEALER", "SELF").contains(mode)) {
            throw new ServiceException("临牌办理方式只能为门店代办或车主自办");
        }
        String city = dto.getRegistrationCity().trim();
        if (city.length() > 64) throw new ServiceException("上牌城市不能超过64个字符");
        if (license.getOwnerHandlingMode() != null) {
            if (license.getOwnerHandlingMode().equals(mode) && city.equals(license.getRegistrationCity())) {
                // App 网络重试或重复点击必须幂等，不能重复追加时间线事件。
                orderDepartmentTaskService.markProcessing(orderId, "license", "register_vehicle");
                return toVo(license);
            }
            throw new ServiceException("办理方式已提交牌证部，不能重复修改；如需变更请联系牌证经办人");
        }
        int updated = licenseMapper.update(null, new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .isNull(CarOrderLicense::getOwnerHandlingMode)
            .set(CarOrderLicense::getOwnerHandlingMode, mode)
            .set(CarOrderLicense::getTempPlateMode, mode)
            .set(CarOrderLicense::getRegistrationCity, city));
        if (updated != 1) {
            CarOrderLicense current = requireOwnerLicense(ownerUserId, orderId);
            if (mode.equals(current.getOwnerHandlingMode()) && city.equals(current.getRegistrationCity())) {
                orderDepartmentTaskService.markProcessing(orderId, "license", "register_vehicle");
                return toVo(current);
            }
            throw new ServiceException("办理方式已由其他请求提交，请刷新后查看");
        }
        license.setOwnerHandlingMode(mode);
        license.setTempPlateMode(mode);
        license.setRegistrationCity(city);
        appendEvent(license, "OWNER_PREFERENCE", "车主选择" + ("SELF".equals(mode) ? "自行办理临牌" : "门店代办临牌") + "，登记城市：" + city);
        orderDepartmentTaskService.markProcessing(orderId, "license", "register_vehicle");
        return toVo(license);
    }

    public CarOrderLicense validateTempPlateUpload(Long ownerUserId, Long orderId, String tempPlateNo) {
        CarOrderLicense license = requireOwnerLicense(ownerUserId, orderId);
        if (!EDITABLE_STATUSES.contains(license.getLicenseStatus())) {
            throw new ServiceException("当前牌证状态不能提交临牌资料");
        }
        if (!"SELF".equals(license.getOwnerHandlingMode())) {
            throw new ServiceException("当前临牌办理方式不是车主自办");
        }
        // 购车发票属于必需上牌资料；只有全部资料（含发票）审核通过后才允许办理临牌。
        if (!"APPROVED".equals(license.getMaterialStatus())) {
            throw new ServiceException("购车发票及上牌资料全部审核通过后才能提交临牌");
        }
        if ("PENDING".equals(license.getTempPlateReviewStatus())) {
            throw new ServiceException("临牌资料已提交审核，请勿重复提交");
        }
        if ("APPROVED".equals(license.getTempPlateReviewStatus())) {
            throw new ServiceException("临牌资料已审核通过，不能重复提交");
        }
        normalizeOptionalTempPlateNo(tempPlateNo);
        return license;
    }

    @Transactional(rollbackFor = Exception.class)
    public OwnerLicenseApplicationVO registerTempPlate(Long ownerUserId, Long orderId, String tempPlateNo, String objectKey) {
        CarOrderLicense license = validateTempPlateUpload(ownerUserId, orderId, tempPlateNo);
        String prefix = "license/" + license.getId() + "/temp-plate/";
        if (objectKey == null || !objectKey.startsWith(prefix)) {
            throw new ServiceException("临牌凭证必须通过当前牌证工单的上传入口提交");
        }
        String normalizedPlateNo = normalizeOptionalTempPlateNo(tempPlateNo);
        LocalDateTime submittedTime = LocalDateTime.now();
        int updated = licenseMapper.update(null, new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .in(CarOrderLicense::getLicenseStatus, EDITABLE_STATUSES)
            .eq(CarOrderLicense::getOwnerHandlingMode, "SELF")
            .and(wrapper -> wrapper.isNull(CarOrderLicense::getTempPlateReviewStatus)
                .or().eq(CarOrderLicense::getTempPlateReviewStatus, "REJECTED"))
            .set(CarOrderLicense::getTempPlateMode, "SELF")
            .set(CarOrderLicense::getTempPlateNo, normalizedPlateNo)
            .set(CarOrderLicense::getTempPlateObjectKey, objectKey)
            .set(CarOrderLicense::getTempPlateReviewStatus, "PENDING")
            .set(CarOrderLicense::getTempPlateReviewRemark, null)
            .set(CarOrderLicense::getTempPlateReviewedTime, null)
            .set(CarOrderLicense::getLicenseStatus, "TEMP_PLATE_REVIEW"));
        if (updated != 1) {
            // 上传前后的状态可能被另一个请求推进，必须以数据库条件更新结果为准，避免重复覆盖凭证和追加事件。
            CarOrderLicense current = requireOwnerLicense(ownerUserId, orderId);
            if ("PENDING".equals(current.getTempPlateReviewStatus())) {
                throw new ServiceException("临牌资料已提交审核，请勿重复提交");
            }
            if ("APPROVED".equals(current.getTempPlateReviewStatus())) {
                throw new ServiceException("临牌资料已审核通过，不能重复提交");
            }
            throw new ServiceException("牌证工单状态已变化，请刷新后重试");
        }
        license.setTempPlateMode("SELF");
        license.setTempPlateNo(normalizedPlateNo);
        license.setTempPlateObjectKey(objectKey);
        license.setTempPlateReviewStatus("PENDING");
        license.setTempPlateReviewRemark(null);
        license.setTempPlateReviewedTime(null);
        license.setLicenseStatus("TEMP_PLATE_REVIEW");
        appendEvent(license, "OWNER_TEMP_PLATE_SUBMIT", "车主提交临牌资料，等待后台审核");
        orderDepartmentTaskService.markProcessing(orderId, "license", "register_vehicle");
        return toVo(license);
    }

    /**
     * 上传文件前校验车主、工单状态和资料类型，避免无效文件先进入对象存储。
     * 行驶证和绿本都是客户确认交车后产生的资料，后台归档完成后不允许继续覆盖。
     */
    public CarOrderLicense validateArchiveMaterialUpload(Long ownerUserId, Long orderId,
                                                         String materialType, String drivingLicenseNo) {
        CarOrderLicense license = requireOwnerLicense(ownerUserId, orderId);
        if (!FORMAL_DOCUMENT_STATUSES.contains(license.getLicenseStatus())) {
            throw new ServiceException("确认交车后才能上传行驶证和机动车登记证书");
        }
        String normalizedType = normalizeArchiveMaterialType(materialType);
        String reviewStatus = ARCHIVE_MATERIAL_DRIVING_LICENSE.equals(normalizedType)
            ? license.getDrivingLicenseReviewStatus() : license.getRegistrationCertificateReviewStatus();
        if ("APPROVED".equals(reviewStatus)) {
            throw new ServiceException("已审核通过的正式资料不能替换");
        }
        if ("PENDING".equals(reviewStatus)) {
            throw new ServiceException("该正式资料正在审核中，请勿重复上传");
        }
        if (ARCHIVE_MATERIAL_DRIVING_LICENSE.equals(normalizedType)) {
            normalizeDrivingLicenseNo(drivingLicenseNo);
        }
        return license;
    }

    /** 将车主上传的单项归档资料登记到工单快照，等待牌证管理员核对后执行正式归档。 */
    @Transactional(rollbackFor = Exception.class)
    public OwnerLicenseApplicationVO registerArchiveMaterial(Long ownerUserId, Long orderId,
                                                             String materialType, String drivingLicenseNo,
                                                             String objectKey) {
        // 旧客户端没有正式车牌号字段，保持兼容并按“未填写”处理。
        return registerArchiveMaterial(ownerUserId, orderId, materialType, drivingLicenseNo, null, objectKey);
    }

    /** 将车主上传的单项归档资料登记到工单快照，等待牌证管理员核对后执行正式归档。 */
    @Transactional(rollbackFor = Exception.class)
    public OwnerLicenseApplicationVO registerArchiveMaterial(Long ownerUserId, Long orderId,
                                                             String materialType, String drivingLicenseNo, String formalPlateNo,
                                                             String objectKey) {
        CarOrderLicense license = validateArchiveMaterialUpload(ownerUserId, orderId, materialType, drivingLicenseNo);
        String normalizedType = normalizeArchiveMaterialType(materialType);
        String prefix = "license/" + license.getId() + "/archive/";
        if (objectKey == null || !objectKey.startsWith(prefix)) {
            throw new ServiceException("归档资料必须通过当前牌证工单的上传入口提交");
        }

        LambdaUpdateWrapper<CarOrderLicense> update = new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .in(CarOrderLicense::getLicenseStatus, FORMAL_DOCUMENT_STATUSES);
        String eventContent;
        if (ARCHIVE_MATERIAL_DRIVING_LICENSE.equals(normalizedType)) {
            update.and(wrapper -> wrapper.isNull(CarOrderLicense::getDrivingLicenseReviewStatus)
                .or().eq(CarOrderLicense::getDrivingLicenseReviewStatus, "REJECTED"));
            String normalizedNo = normalizeDrivingLicenseNo(drivingLicenseNo);
            update.set(CarOrderLicense::getDrivingLicenseNo, normalizedNo)
                .set(CarOrderLicense::getDrivingLicenseObjectKey, objectKey)
                .set(CarOrderLicense::getDrivingLicenseReviewStatus, "PENDING")
                .set(CarOrderLicense::getDrivingLicenseReviewRemark, null)
                .set(CarOrderLicense::getDrivingLicenseReviewedBy, null)
                .set(CarOrderLicense::getDrivingLicenseReviewedTime, null);
            license.setDrivingLicenseNo(normalizedNo);
            license.setDrivingLicenseObjectKey(objectKey);
            license.setDrivingLicenseReviewStatus("PENDING");
            license.setDrivingLicenseReviewRemark(null);
            license.setDrivingLicenseReviewedBy(null);
            license.setDrivingLicenseReviewedTime(null);
            eventContent = "车主上传行驶证，等待牌证部归档";
        } else {
            update.and(wrapper -> wrapper.isNull(CarOrderLicense::getRegistrationCertificateReviewStatus)
                .or().eq(CarOrderLicense::getRegistrationCertificateReviewStatus, "REJECTED"));
            update.set(CarOrderLicense::getRegistrationArchiveObjectKey, objectKey)
                .set(CarOrderLicense::getFormalRegistrationCertificateObjectKey, objectKey)
                .set(CarOrderLicense::getRegistrationCertificateReviewStatus, "PENDING")
                .set(CarOrderLicense::getRegistrationCertificateReviewRemark, null)
                .set(CarOrderLicense::getRegistrationCertificateReviewedBy, null)
                .set(CarOrderLicense::getRegistrationCertificateReviewedTime, null);
            license.setRegistrationArchiveObjectKey(objectKey);
            license.setFormalRegistrationCertificateObjectKey(objectKey);
            license.setRegistrationCertificateReviewStatus("PENDING");
            license.setRegistrationCertificateReviewRemark(null);
            license.setRegistrationCertificateReviewedBy(null);
            license.setRegistrationCertificateReviewedTime(null);
            eventContent = "车主上传机动车登记证书（绿本），等待牌证部归档";
        }
        String normalizedFormalPlateNo = normalizeOptionalPlateNo(formalPlateNo);
        if (normalizedFormalPlateNo != null) {
            update.set(CarOrderLicense::getPlateNo, normalizedFormalPlateNo);
            license.setPlateNo(normalizedFormalPlateNo);
        }
        boolean bothUploaded = license.getDrivingLicenseObjectKey() != null
            && license.getFormalRegistrationCertificateObjectKey() != null;
        boolean hasRejectedDocument = "REJECTED".equals(license.getDrivingLicenseReviewStatus())
            || "REJECTED".equals(license.getRegistrationCertificateReviewStatus());
        if (bothUploaded && !hasRejectedDocument) {
            update.set(CarOrderLicense::getLicenseStatus, "FORMAL_DOC_REVIEW");
            update.set(CarOrderLicense::getMaterialRemark, null);
            license.setLicenseStatus("FORMAL_DOC_REVIEW");
            license.setMaterialRemark(null);
        } else if ("FORMAL_DOC_REJECTED".equals(license.getLicenseStatus())) {
            update.set(CarOrderLicense::getLicenseStatus, "FORMAL_DOC_REJECTED");
        }
        int round = license.getFormalDocumentReviewRound() == null ? 0 : license.getFormalDocumentReviewRound();
        update.set(CarOrderLicense::getFormalDocumentReviewRound, round + 1);
        license.setFormalDocumentReviewRound(round + 1);
        if (licenseMapper.update(null, update) != 1) {
            throw new ServiceException("牌证工单状态已变化，请刷新后重试");
        }
        appendEvent(license, "OWNER_ARCHIVE_MATERIAL_SUBMIT", eventContent);
        orderDepartmentTaskService.markProcessing(orderId, "license", "register_vehicle");
        return toVo(license);
    }

    private CarOrderLicense requireOwnerLicense(Long ownerUserId, Long orderId) {
        requireOwnerOrder(ownerUserId, orderId);
        CarOrderLicense license = licenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId).last("limit 1"));
        if (license == null) throw new ServiceException("牌证部尚未创建上牌工单");
        return license;
    }

    private CarOrder requireOwnerOrder(Long ownerUserId, Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        Long actualOwner = order == null ? null : (order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId());
        if (order == null || !Objects.equals(actualOwner, ownerUserId)) {
            throw new ServiceException("购车订单不存在或不属于当前车主");
        }
        // 牌证工单只服务于新车购车订单。先完成归属校验再判断订单类型，避免向无权用户泄露订单业务类型。
        if (!"new_car".equals(order.getOrderType())) {
            throw new ServiceException("当前订单不是新车购车订单，不能办理牌证");
        }
        return order;
    }

    private String normalizeOptionalPlateNo(String value) {
        String plateNo = value == null ? "" : value.trim().toUpperCase();
        if (plateNo.isEmpty()) return null;
        if (!plateNo.matches("^[\\u4e00-\\u9fa5][A-Z][A-Z0-9]{5,6}$")) {
            throw new ServiceException("请输入正确的车牌号");
        }
        return plateNo;
    }

    private String normalizeOptionalTempPlateNo(String value) {
        String plateNo = value == null ? "" : value.trim().toUpperCase();
        if (plateNo.isEmpty()) return null;
        if (plateNo.length() > 32 || !plateNo.matches("^[\\u4e00-\\u9fa5A-Z0-9·\\-]+$")) {
            throw new ServiceException("临牌号码格式不正确");
        }
        return plateNo;
    }

    private String normalizeArchiveMaterialType(String value) {
        String materialType = value == null ? "" : value.trim().toUpperCase();
        if (ARCHIVE_MATERIAL_REGISTRATION_ARCHIVE.equals(materialType)) {
            return ARCHIVE_MATERIAL_REGISTRATION_CERTIFICATE;
        }
        if (!Set.of(ARCHIVE_MATERIAL_DRIVING_LICENSE, ARCHIVE_MATERIAL_REGISTRATION_CERTIFICATE).contains(materialType)) {
            throw new ServiceException("归档资料类型只能为行驶证或机动车登记证书");
        }
        return materialType;
    }

    private String normalizeDrivingLicenseNo(String value) {
        String drivingLicenseNo = value == null ? "" : value.trim();
        if (drivingLicenseNo.isEmpty()) throw new ServiceException("行驶证编号不能为空");
        if (drivingLicenseNo.length() > 32) throw new ServiceException("行驶证编号不能超过32个字符");
        return drivingLicenseNo;
    }

    private void appendEvent(CarOrderLicense license, String type, String content) {
        CarOrderLicenseEvent event = new CarOrderLicenseEvent();
        event.setLicenseId(license.getId());
        event.setEventType(type);
        event.setFromStatus(license.getLicenseStatus());
        event.setToStatus(license.getLicenseStatus());
        event.setEventContent(content);
        event.setOperatorName("车主");
        event.setCreateBy("owner-app");
        eventMapper.insert(event);
    }

    private OwnerLicenseApplicationVO toVo(CarOrderLicense license) {
        OwnerLicenseApplicationVO result = new OwnerLicenseApplicationVO();
        result.setLicenseId(license.getId());
        result.setOrderId(license.getOrderId());
        CarOrder order = orderMapper.selectById(license.getOrderId());
        result.setPaymentType(order == null || order.getPaymentType() == null ? null : order.getPaymentType().getValue());
        result.setLicenseStatus(license.getLicenseStatus());
        result.setMaterialStatus(license.getMaterialStatus());
        result.setOwnerHandlingMode(license.getOwnerHandlingMode());
        result.setRegistrationCity(license.getRegistrationCity());
        result.setTempPlateMode(license.getTempPlateMode());
        result.setTempPlateNo(license.getTempPlateNo());
        result.setTempPlateUploaded(license.getTempPlateObjectKey() != null);
        result.setTempPlateReviewStatus(license.getTempPlateReviewStatus());
        result.setTempPlateReviewRemark(license.getTempPlateReviewRemark());
        result.setOwnerSubmittedPlateNo(license.getOwnerSubmittedPlateNo());
        result.setOwnerSelectionSubmittedTime(license.getOwnerSelectionSubmittedTime());
        result.setOwnerSelectionReviewStatus(license.getOwnerSelectionReviewStatus());
        result.setOwnerSelectionReviewRemark(license.getOwnerSelectionReviewRemark());
        result.setFinalPlateNo(license.getPlateNo());
        result.setDrivingLicenseNo(license.getDrivingLicenseNo());
        result.setDrivingLicenseUploaded(license.getDrivingLicenseObjectKey() != null);
        result.setDrivingLicenseReviewStatus(license.getDrivingLicenseReviewStatus());
        result.setDrivingLicenseReviewRemark(license.getDrivingLicenseReviewRemark());
        result.setRegistrationArchiveUploaded(license.getRegistrationArchiveObjectKey() != null);
        result.setRegistrationCertificateUploaded(license.getFormalRegistrationCertificateObjectKey() != null
            || license.getRegistrationArchiveObjectKey() != null);
        result.setRegistrationCertificateReviewStatus(license.getRegistrationCertificateReviewStatus());
        result.setRegistrationCertificateReviewRemark(license.getRegistrationCertificateReviewRemark());
        result.setFormalDocumentReviewRound(license.getFormalDocumentReviewRound());
        result.setMaterialRemark(license.getMaterialRemark());
        return result;
    }
}
