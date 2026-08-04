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

/** 车主侧牌证申请和自主选号结果提交服务。 */
@Service
@RequiredArgsConstructor
public class OwnerLicenseApplicationService {
    public static final String ARCHIVE_MATERIAL_DRIVING_LICENSE = "DRIVING_LICENSE";
    public static final String ARCHIVE_MATERIAL_REGISTRATION_ARCHIVE = "REGISTRATION_ARCHIVE";

    private static final Set<String> EDITABLE_STATUSES = Set.of(
        "PENDING_MATERIAL", "MATERIAL_REVIEW", "MATERIAL_REJECTED", "PROCESSING");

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
            throw new ServiceException("办理方式只能为门店代办或自行选号");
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
        license.setRegistrationCity(city);
        appendEvent(license, "OWNER_PREFERENCE", "车主选择" + ("SELF".equals(mode) ? "自行选号" : "门店代办") + "，上牌城市：" + city);
        orderDepartmentTaskService.markProcessing(orderId, "license", "register_vehicle");
        return toVo(license);
    }

    public CarOrderLicense validateSelectionUpload(Long ownerUserId, Long orderId, String plateNo) {
        CarOrderLicense license = requireOwnerLicense(ownerUserId, orderId);
        if (!EDITABLE_STATUSES.contains(license.getLicenseStatus())) {
            throw new ServiceException("当前牌证状态不能提交选号结果");
        }
        if (!"SELF".equals(license.getOwnerHandlingMode())) {
            throw new ServiceException("当前办理方式不是车主自行选号");
        }
        if ("PENDING".equals(license.getOwnerSelectionReviewStatus())) {
            throw new ServiceException("选号结果已提交牌证部核验，请勿重复提交");
        }
        if ("APPROVED".equals(license.getOwnerSelectionReviewStatus())) {
            throw new ServiceException("选号结果已核验通过，不能重复提交");
        }
        normalizePlateNo(plateNo);
        return license;
    }

    @Transactional(rollbackFor = Exception.class)
    public OwnerLicenseApplicationVO registerSelection(Long ownerUserId, Long orderId, String plateNo, String objectKey) {
        CarOrderLicense license = validateSelectionUpload(ownerUserId, orderId, plateNo);
        String prefix = "license/" + license.getId() + "/owner-selection/";
        if (objectKey == null || !objectKey.startsWith(prefix)) {
            throw new ServiceException("选号凭证必须通过当前牌证工单的上传入口提交");
        }
        String normalizedPlateNo = normalizePlateNo(plateNo);
        LocalDateTime submittedTime = LocalDateTime.now();
        int updated = licenseMapper.update(null, new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .in(CarOrderLicense::getLicenseStatus, EDITABLE_STATUSES)
            .eq(CarOrderLicense::getOwnerHandlingMode, "SELF")
            .and(wrapper -> wrapper.isNull(CarOrderLicense::getOwnerSelectionReviewStatus)
                .or().eq(CarOrderLicense::getOwnerSelectionReviewStatus, "REJECTED"))
            .set(CarOrderLicense::getOwnerSubmittedPlateNo, normalizedPlateNo)
            .set(CarOrderLicense::getOwnerSelectionVoucherObjectKey, objectKey)
            .set(CarOrderLicense::getOwnerSelectionSubmittedTime, submittedTime)
            .set(CarOrderLicense::getOwnerSelectionReviewStatus, "PENDING")
            .set(CarOrderLicense::getOwnerSelectionReviewRemark, null)
            .set(CarOrderLicense::getOwnerSelectionReviewedTime, null));
        if (updated != 1) {
            // 上传前后的状态可能被另一个请求推进，必须以数据库条件更新结果为准，避免重复覆盖凭证和追加事件。
            CarOrderLicense current = requireOwnerLicense(ownerUserId, orderId);
            if ("PENDING".equals(current.getOwnerSelectionReviewStatus())) {
                throw new ServiceException("选号结果已提交牌证部核验，请勿重复提交");
            }
            if ("APPROVED".equals(current.getOwnerSelectionReviewStatus())) {
                throw new ServiceException("选号结果已核验通过，不能重复提交");
            }
            throw new ServiceException("牌证工单状态已变化，请刷新后重试");
        }
        license.setOwnerSubmittedPlateNo(normalizedPlateNo);
        license.setOwnerSelectionVoucherObjectKey(objectKey);
        license.setOwnerSelectionSubmittedTime(submittedTime);
        license.setOwnerSelectionReviewStatus("PENDING");
        license.setOwnerSelectionReviewRemark(null);
        license.setOwnerSelectionReviewedTime(null);
        appendEvent(license, "OWNER_SELECTION_SUBMIT", "车主提交自主选号结果，等待牌证部核验");
        orderDepartmentTaskService.markProcessing(orderId, "license", "register_vehicle");
        return toVo(license);
    }

    /**
     * 上传文件前校验车主、工单状态和资料类型，避免无效文件先进入对象存储。
     * 行驶证和备案资料都是选号完成后产生的归档资料，归档完成后不允许车主继续覆盖。
     */
    public CarOrderLicense validateArchiveMaterialUpload(Long ownerUserId, Long orderId,
                                                         String materialType, String drivingLicenseNo) {
        CarOrderLicense license = requireOwnerLicense(ownerUserId, orderId);
        if (!"SELECTED".equals(license.getLicenseStatus())) {
            throw new ServiceException("完成选号后才能上传行驶证和备案资料");
        }
        String normalizedType = normalizeArchiveMaterialType(materialType);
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
        CarOrderLicense license = validateArchiveMaterialUpload(ownerUserId, orderId, materialType, drivingLicenseNo);
        String normalizedType = normalizeArchiveMaterialType(materialType);
        String prefix = "license/" + license.getId() + "/archive/";
        if (objectKey == null || !objectKey.startsWith(prefix)) {
            throw new ServiceException("归档资料必须通过当前牌证工单的上传入口提交");
        }

        LambdaUpdateWrapper<CarOrderLicense> update = new LambdaUpdateWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getId, license.getId())
            .eq(CarOrderLicense::getLicenseStatus, "SELECTED");
        String eventContent;
        if (ARCHIVE_MATERIAL_DRIVING_LICENSE.equals(normalizedType)) {
            String normalizedNo = normalizeDrivingLicenseNo(drivingLicenseNo);
            update.set(CarOrderLicense::getDrivingLicenseNo, normalizedNo)
                .set(CarOrderLicense::getDrivingLicenseObjectKey, objectKey);
            license.setDrivingLicenseNo(normalizedNo);
            license.setDrivingLicenseObjectKey(objectKey);
            eventContent = "车主上传行驶证，等待牌证部归档";
        } else {
            update.set(CarOrderLicense::getRegistrationArchiveObjectKey, objectKey);
            license.setRegistrationArchiveObjectKey(objectKey);
            eventContent = "车主上传车辆备案资料，等待牌证部归档";
        }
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
        return order;
    }

    private String normalizePlateNo(String value) {
        String plateNo = value == null ? "" : value.trim().toUpperCase();
        if (!plateNo.matches("^[\\u4e00-\\u9fa5][A-Z][A-Z0-9]{5,6}$")) {
            throw new ServiceException("请输入正确的最终车牌号");
        }
        return plateNo;
    }

    private String normalizeArchiveMaterialType(String value) {
        String materialType = value == null ? "" : value.trim().toUpperCase();
        if (!Set.of(ARCHIVE_MATERIAL_DRIVING_LICENSE, ARCHIVE_MATERIAL_REGISTRATION_ARCHIVE).contains(materialType)) {
            throw new ServiceException("归档资料类型只能为行驶证或车辆备案资料");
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
        result.setLicenseStatus(license.getLicenseStatus());
        result.setMaterialStatus(license.getMaterialStatus());
        result.setOwnerHandlingMode(license.getOwnerHandlingMode());
        result.setRegistrationCity(license.getRegistrationCity());
        result.setOwnerSubmittedPlateNo(license.getOwnerSubmittedPlateNo());
        result.setOwnerSelectionSubmittedTime(license.getOwnerSelectionSubmittedTime());
        result.setOwnerSelectionReviewStatus(license.getOwnerSelectionReviewStatus());
        result.setOwnerSelectionReviewRemark(license.getOwnerSelectionReviewRemark());
        result.setFinalPlateNo(license.getPlateNo());
        result.setDrivingLicenseNo(license.getDrivingLicenseNo());
        result.setDrivingLicenseUploaded(license.getDrivingLicenseObjectKey() != null);
        result.setRegistrationArchiveUploaded(license.getRegistrationArchiveObjectKey() != null);
        result.setMaterialRemark(license.getMaterialRemark());
        return result;
    }
}
