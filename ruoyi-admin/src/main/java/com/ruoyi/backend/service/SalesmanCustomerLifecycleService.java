package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.backend.entity.vo.SalesmanCustomerLifecycleVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.SalesLeadStatus;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistSalesLeadMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 成交车主生命周期聚合服务。
 *
 * <p>成交线索是业务员端的访问入口，历史成交订单上的 referrerUserId 是不可变的归属快照。
 * 因此这里同时校验线索负责人和成交订单归属，既支持正常转派，也不会因为客户当前归属变化而
 * 让原成交业务员看不到自己的成交客户。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanCustomerLifecycleService {

    private static final String NEW_CAR = "new_car";
    private static final String REFERRAL_CAR = "car";
    private static final String CANCELLED = "cancelled";
    private static final int TIMELINE_LIMIT = 30;

    private final DistSalesLeadMapper leadMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarVariantMapper variantMapper;
    private final CarModelMapper modelMapper;
    private final CarInsurancePolicyMapper insuranceMapper;
    private final DistAccessoryOrderMapper accessoryMapper;
    private final DistMaintenanceOrderMapper maintenanceMapper;
    private final DistRescueOrderMapper rescueMapper;
    private final DistAfterSaleCaseMapper afterSaleCaseMapper;
    private final DistChargingOrderMapper chargingMapper;
    private final DistReferralRecordMapper referralMapper;
    private final DistUserMapper userMapper;
    private final SalesmanStoreAccessService salesmanStoreAccessService;
    private final ICarOrderService carOrderService;

    public SalesmanCustomerLifecycleVO getLifecycle(Long salesmanId, Long leadId) {
        DistUser salesman = salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        DistSalesLead lead = leadMapper.selectById(leadId);
        if (lead == null || !Objects.equals(lead.getStoreId(), salesman.getStoreId())
            || lead.getLeadStatus() != SalesLeadStatus.ORDERED) {
            throw new ServiceException("成交客户不存在");
        }

        List<CarOrder> customerOrders = listCustomerCarOrders(lead.getCustomerUserId());
        if (!isHistoricalOwner(salesmanId, lead, customerOrders)) {
            throw new ServiceException("无权查看该成交客户");
        }

        Long customerUserId = resolveCustomerUserId(lead, customerOrders);
        if (customerUserId != null) {
            List<CarOrder> allCustomerOrders = listCustomerCarOrders(customerUserId);
            customerOrders = allCustomerOrders;
        }
        DistUser customer = customerUserId == null ? null : userMapper.selectById(customerUserId);

        Map<Long, VehicleSnapshot> vehicleSnapshots = new HashMap<>();
        List<SalesmanCustomerLifecycleVO.PurchaseRecordVO> purchases = customerOrders.stream()
            .filter(order -> !isCancelled(order))
            .sorted(Comparator.comparing(this::orderOccurredAt,
                    Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(CarOrder::getId, Comparator.nullsLast(Comparator.reverseOrder())))
            .map(order -> toPurchase(order, vehicleSnapshots))
            .collect(Collectors.toList());

        List<Long> orderIds = customerOrders.stream().map(CarOrder::getId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<CarInsurancePolicy> insurancePolicies = orderIds.isEmpty() ? Collections.emptyList()
            : insuranceMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
                .in(CarInsurancePolicy::getOrderId, orderIds)
                .orderByDesc(CarInsurancePolicy::getCreateTime));
        List<DistMaintenanceOrder> maintenanceOrders = customerUserId == null ? Collections.emptyList()
            : maintenanceMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getUserId, customerUserId)
                .orderByDesc(DistMaintenanceOrder::getCreateTime));
        List<DistRescueOrder> rescueOrders = customerUserId == null ? Collections.emptyList()
            : rescueMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getUserId, customerUserId)
                .orderByDesc(DistRescueOrder::getCreateTime));
        List<DistAfterSaleCase> cases = customerUserId == null ? Collections.emptyList()
            : afterSaleCaseMapper.selectList(new LambdaQueryWrapper<DistAfterSaleCase>()
                .eq(DistAfterSaleCase::getUserId, customerUserId)
                .orderByDesc(DistAfterSaleCase::getCreateTime));
        List<DistAccessoryOrder> accessories = customerUserId == null ? Collections.emptyList()
            : accessoryMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getUserId, customerUserId)
                .orderByDesc(DistAccessoryOrder::getCreateTime));
        List<DistChargingOrder> chargingOrders = customerUserId == null ? Collections.emptyList()
            : chargingMapper.selectList(new LambdaQueryWrapper<DistChargingOrder>()
                .eq(DistChargingOrder::getUserId, customerUserId)
                .orderByDesc(DistChargingOrder::getCreateTime));

        List<SalesmanCustomerLifecycleVO.MaintenanceRecordVO> maintenance = maintenanceOrders.stream()
            .map(this::toMaintenance).collect(Collectors.toList());
        List<SalesmanCustomerLifecycleVO.InsuranceRecordVO> insurance = insurancePolicies.stream()
            .map(this::toInsurance).collect(Collectors.toList());
        List<SalesmanCustomerLifecycleVO.OrderRecordVO> accessoryRecords = accessories.stream()
            .map(this::toAccessory).collect(Collectors.toList());
        List<SalesmanCustomerLifecycleVO.ChargingRecordVO> charging = chargingOrders.stream()
            .map(this::toCharging).collect(Collectors.toList());
        List<SalesmanCustomerLifecycleVO.AfterSaleRecordVO> afterSale = new ArrayList<>();
        // 维保/救援会各自生成一条售后案件和一条实际工单；展示时保留实际工单，避免同一服务重复计数。
        afterSale.addAll(cases.stream()
            .filter(item -> !"maintenance".equals(item.getSourceOrderType())
                && !"rescue".equals(item.getSourceOrderType()))
            .map(this::toCase).collect(Collectors.toList()));
        afterSale.addAll(maintenanceOrders.stream().map(this::toAfterSale).collect(Collectors.toList()));
        afterSale.addAll(rescueOrders.stream().map(this::toAfterSale).collect(Collectors.toList()));
        afterSale.sort(Comparator.comparing(SalesmanCustomerLifecycleVO.AfterSaleRecordVO::getOccurredAt,
            Comparator.nullsLast(LocalDateTime::compareTo)).reversed());

        List<AppOrderRepaymentDetailVO> loans = customerUserId == null ? Collections.emptyList()
            : customerOrders.stream()
                .filter(order -> !isCancelled(order) && order.getId() != null)
                .map(order -> carOrderService.getRepaymentDetailForCustomer(customerUserId, order.getId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        SalesmanCustomerLifecycleVO.ReferralSummaryVO referrals = buildReferralSummary(customerUserId);
        SalesmanCustomerLifecycleVO.VehicleVO vehicle = buildVehicle(customerOrders, vehicleSnapshots);
        List<SalesmanCustomerLifecycleVO.TimelineItemVO> timeline = buildTimeline(
            purchases, maintenance, insurance, accessoryRecords, afterSale, charging, loans);

        SalesmanCustomerLifecycleVO.CustomerVO customerVO = SalesmanCustomerLifecycleVO.CustomerVO.builder()
            .leadId(lead.getId())
            .userId(customerUserId)
            .storeId(lead.getStoreId())
            .name(customer != null ? firstNonBlank(customer.getRealName(), lead.getCustomerName()) : lead.getCustomerName())
            .phone(customer != null ? firstNonBlank(customer.getPhone(), lead.getCustomerPhone()) : lead.getCustomerPhone())
            .avatar(customer == null ? null : customer.getAvatar())
            .build();

        SalesmanCustomerLifecycleVO.SummaryVO summary = SalesmanCustomerLifecycleVO.SummaryVO.builder()
            .purchaseCount(purchases.size())
            .maintenanceCount(maintenance.size())
            .insuranceCount(insurance.size())
            .accessoryCount(accessoryRecords.size())
            .afterSaleCount(afterSale.size())
            .chargingCount(charging.size())
            .loanCount(loans.size())
            .build();
        return SalesmanCustomerLifecycleVO.builder()
            .customer(customerVO)
            .vehicle(vehicle)
            .summary(summary)
            .referrals(referrals)
            .purchases(purchases)
            .maintenance(maintenance)
            .insurance(insurance)
            .accessories(accessoryRecords)
            .afterSale(afterSale)
            .charging(charging)
            .loans(loans)
            .timeline(timeline)
            .build();
    }

    private List<CarOrder> listCustomerCarOrders(Long customerUserId) {
        if (customerUserId == null) return new ArrayList<>();
        return new ArrayList<>(orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getOrderType, NEW_CAR)
            .and(wrapper -> wrapper.eq(CarOrder::getCustomerUserId, customerUserId)
                .or().isNull(CarOrder::getCustomerUserId).eq(CarOrder::getUserId, customerUserId))
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .orderByDesc(CarOrder::getId)));
    }

    /**
     * 线索负责人和订单转介绍人都是成交归属快照。当前线索表未保存转换订单主键，
     * 因而以客户全部有效新车订单的 referrerUserId 作为历史归属依据。
     */
    private boolean isHistoricalOwner(Long salesmanId, DistSalesLead lead, List<CarOrder> orders) {
        if (salesmanId.equals(lead.getAssignedSalesmanId())) return true;
        return orders.stream().anyMatch(order -> salesmanId.equals(order.getReferrerUserId()));
    }

    private Long resolveCustomerUserId(DistSalesLead lead, List<CarOrder> orders) {
        if (lead.getCustomerUserId() != null) return lead.getCustomerUserId();
        return orders.stream().map(this::resolveOrderOwner).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private Long resolveOrderOwner(CarOrder order) {
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private boolean isCancelled(CarOrder order) {
        return order == null || CarOrderStatus.CANCELED.equals(order.getOrderStatus());
    }

    private SalesmanCustomerLifecycleVO.PurchaseRecordVO toPurchase(CarOrder order,
                                                                      Map<Long, VehicleSnapshot> snapshots) {
        VehicleSnapshot snapshot = snapshots.computeIfAbsent(order.getId(), ignored -> loadVehicleSnapshot(order));
        return SalesmanCustomerLifecycleVO.PurchaseRecordVO.builder()
            .orderId(order.getId())
            .orderNo(order.getOrderNo())
            .modelName(snapshot.modelName)
            .variantName(snapshot.variantName)
            .orderStatus(order.getOrderStatus() == null ? null : order.getOrderStatus().getCode())
            .paymentType(order.getPaymentType() == null ? null : order.getPaymentType().getValue())
            .purchaseDate(snapshot.purchaseDate)
            .paidTime(order.getOrderPaidTime())
            .deliveredTime(order.getDeliveredTime())
            .totalAmountCents(order.getTotalAmount())
            .occurredAt(orderOccurredAt(order))
            .build();
    }

    private VehicleSnapshot loadVehicleSnapshot(CarOrder order) {
        CarOrderInfo info = orderInfoMapper.selectOne(new LambdaQueryWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, order.getId()).last("limit 1"));
        CarVariant variant = info == null || info.getVariantId() == null ? null : variantMapper.selectById(info.getVariantId());
        CarModel model = variant == null || variant.getModelId() == null ? null : modelMapper.selectById(variant.getModelId());
        return new VehicleSnapshot(
            model == null ? null : model.getName(),
            variant == null ? null : variant.getName(),
            model == null ? null : model.getBrand(),
            model == null ? null : model.getImagePath(),
            info == null ? null : info.getPurchaseDate());
    }

    private SalesmanCustomerLifecycleVO.VehicleVO buildVehicle(List<CarOrder> orders,
                                                                Map<Long, VehicleSnapshot> snapshots) {
        CarOrder latest = orders.stream().filter(order -> !isCancelled(order)).max(
            Comparator.comparing(this::orderOccurredAt, Comparator.nullsLast(LocalDateTime::compareTo))
                .thenComparing(CarOrder::getId, Comparator.nullsLast(Long::compareTo))).orElse(null);
        if (latest == null) return null;
        VehicleSnapshot snapshot = snapshots.computeIfAbsent(latest.getId(), ignored -> loadVehicleSnapshot(latest));
        return SalesmanCustomerLifecycleVO.VehicleVO.builder()
            .orderId(latest.getId())
            .orderNo(latest.getOrderNo())
            .modelName(snapshot.modelName)
            .variantName(snapshot.variantName)
            .brand(snapshot.brand)
            .image(snapshot.image)
            .orderStatus(latest.getOrderStatus() == null ? null : latest.getOrderStatus().getCode())
            .purchaseDate(snapshot.purchaseDate)
            .paidTime(latest.getOrderPaidTime())
            .deliveredTime(latest.getDeliveredTime())
            .totalAmountCents(latest.getTotalAmount())
            .build();
    }

    private SalesmanCustomerLifecycleVO.MaintenanceRecordVO toMaintenance(DistMaintenanceOrder order) {
        return SalesmanCustomerLifecycleVO.MaintenanceRecordVO.builder()
            .id(order.getId()).orderNo(order.getOrderNo()).orderStatus(maintenanceStatus(order.getOrderStatus()))
            .payStatus(order.getPayStatus()).appointmentDate(order.getAppointmentDate())
            .appointmentTime(order.getAppointmentTime()).finishTime(order.getFinishTime())
            .totalAmount(order.getTotalAmount()).occurredAt(dateToLocalDateTime(order.getCreateTime())).build();
    }

    private SalesmanCustomerLifecycleVO.InsuranceRecordVO toInsurance(CarInsurancePolicy policy) {
        return SalesmanCustomerLifecycleVO.InsuranceRecordVO.builder()
            .id(policy.getId()).orderId(policy.getOrderId()).policyNo(policy.getPolicyNo())
            .insurerName(policy.getInsurerName()).productName(policy.getProductName())
            .insuranceType(policy.getInsuranceType()).status(policy.getStatus())
            .effectiveDate(policy.getEffectiveDate()).expiryDate(policy.getExpiryDate())
            .premiumCents(policy.getPremiumCents()).payStatus(policy.getPayStatus())
            .paidTime(policy.getPaidTime()).occurredAt(dateToLocalDateTime(policy.getCreateTime())).build();
    }

    private SalesmanCustomerLifecycleVO.OrderRecordVO toAccessory(DistAccessoryOrder order) {
        return SalesmanCustomerLifecycleVO.OrderRecordVO.builder()
            .id(order.getId()).orderNo(order.getOrderNo()).orderStatus(accessoryStatus(order.getOrderStatus()))
            .totalAmount(order.getPayAmount() != null ? order.getPayAmount() : order.getTotalAmount())
            .paidAt(order.getPaidAt()).completedAt(order.getCompletedAt())
            .occurredAt(dateToLocalDateTime(order.getCreateTime())).title("配件订单")
            .detail(firstNonBlank(order.getInstallationMethod(), order.getDeliveryMethod())).build();
    }

    private SalesmanCustomerLifecycleVO.ChargingRecordVO toCharging(DistChargingOrder order) {
        return SalesmanCustomerLifecycleVO.ChargingRecordVO.builder()
            .id(order.getId()).orderNo(order.getOrderNo())
            .orderStatus(chargingStatus(order.getOrderStatus() == null ? null : order.getOrderStatus().getCode()))
            .payStatus(order.getPayStatus() == null ? null : String.valueOf(order.getPayStatus().getCode()))
            .stationId(order.getStationId()).pileId(order.getPileId()).startTime(order.getStartTime())
            .endTime(order.getEndTime()).durationMin(order.getDurationMin()).electricityKwh(order.getElectricityKwh())
            .totalAmount(order.getTotalAmount()).occurredAt(order.getStartTime() != null ? order.getStartTime() : dateToLocalDateTime(order.getCreateTime()))
            .build();
    }

    private SalesmanCustomerLifecycleVO.AfterSaleRecordVO toCase(DistAfterSaleCase item) {
        return SalesmanCustomerLifecycleVO.AfterSaleRecordVO.builder()
            .id(item.getId()).type("case").caseNo(item.getCaseNo()).title(item.getTitle())
            .status(item.getCaseStatus()).priority(item.getPriority()).detail(item.getContent())
            .occurredAt(dateToLocalDateTime(item.getCreateTime())).closedTime(item.getClosedTime()).build();
    }

    private SalesmanCustomerLifecycleVO.AfterSaleRecordVO toAfterSale(DistMaintenanceOrder item) {
        return SalesmanCustomerLifecycleVO.AfterSaleRecordVO.builder()
            .id(item.getId()).type("maintenance").orderNo(item.getOrderNo()).title("维保工单")
            .status(maintenanceStatus(item.getOrderStatus())).totalAmount(item.getTotalAmount())
            .detail(firstNonBlank(item.getAppointmentDate() == null ? null : item.getAppointmentDate().toString(), item.getAppointmentTime()))
            .occurredAt(dateToLocalDateTime(item.getCreateTime())).closedTime(item.getFinishTime()).build();
    }

    private SalesmanCustomerLifecycleVO.AfterSaleRecordVO toAfterSale(DistRescueOrder item) {
        return SalesmanCustomerLifecycleVO.AfterSaleRecordVO.builder()
            .id(item.getId()).type("rescue").orderNo(item.getOrderNo()).title(firstNonBlank(item.getServiceName(), "道路救援"))
            .status(rescueStatus(item.getOrderStatus())).totalAmount(item.getTotalAmount()).detail(item.getFaultDesc())
            .occurredAt(dateToLocalDateTime(item.getCreateTime())).closedTime(item.getFinishTime()).build();
    }

    private SalesmanCustomerLifecycleVO.ReferralSummaryVO buildReferralSummary(Long customerUserId) {
        if (customerUserId == null) {
            return SalesmanCustomerLifecycleVO.ReferralSummaryVO.builder().customerCount(0).orderCount(0).build();
        }
        List<DistReferralRecord> records = referralMapper.selectList(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, customerUserId)
            .eq(DistReferralRecord::getReferralType, REFERRAL_CAR)
            .and(wrapper -> wrapper.ne(DistReferralRecord::getStatus, CANCELLED).or().isNull(DistReferralRecord::getStatus)));
        Set<Long> referredCustomers = records.stream()
            .map(record -> record.getRefereeUserId() != null ? record.getRefereeUserId() : record.getBindUserId())
            .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> orderIds = records.stream().map(DistReferralRecord::getOrderId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (!orderIds.isEmpty()) {
            List<CarOrder> linkedOrders = orderMapper.selectBatchIds(orderIds);
            orderIds = linkedOrders.stream().filter(order -> !isCancelled(order)).map(CarOrder::getId).collect(Collectors.toSet());
        }
        return SalesmanCustomerLifecycleVO.ReferralSummaryVO.builder()
            .customerCount(referredCustomers.size()).orderCount(orderIds.size()).build();
    }

    private List<SalesmanCustomerLifecycleVO.TimelineItemVO> buildTimeline(
        List<SalesmanCustomerLifecycleVO.PurchaseRecordVO> purchases,
        List<SalesmanCustomerLifecycleVO.MaintenanceRecordVO> maintenance,
        List<SalesmanCustomerLifecycleVO.InsuranceRecordVO> insurance,
        List<SalesmanCustomerLifecycleVO.OrderRecordVO> accessories,
        List<SalesmanCustomerLifecycleVO.AfterSaleRecordVO> afterSale,
        List<SalesmanCustomerLifecycleVO.ChargingRecordVO> charging,
        List<AppOrderRepaymentDetailVO> loans) {
        List<SalesmanCustomerLifecycleVO.TimelineItemVO> result = new ArrayList<>();
        purchases.forEach(item -> result.add(timeline("purchase", "购车记录", item.getModelName(), item.getOrderStatus(), item.getOccurredAt())));
        maintenance.forEach(item -> result.add(timeline("maintenance", "保养记录", item.getOrderNo(), item.getOrderStatus(), item.getOccurredAt())));
        insurance.forEach(item -> result.add(timeline("insurance", "保险记录", firstNonBlank(item.getProductName(), item.getPolicyNo()), item.getStatus(), item.getOccurredAt())));
        accessories.forEach(item -> result.add(timeline("accessory", "配件订单", item.getOrderNo(), item.getOrderStatus(), item.getOccurredAt())));
        afterSale.forEach(item -> result.add(timeline(item.getType(), "售后工单", firstNonBlank(item.getOrderNo(), item.getCaseNo(), item.getTitle()), item.getStatus(), item.getOccurredAt())));
        charging.forEach(item -> result.add(timeline("charging", "充电订单", item.getOrderNo(), item.getOrderStatus(), item.getOccurredAt())));
        loans.forEach(item -> {
            LocalDateTime occurredAt = item.getNextRepayment() == null || item.getNextRepayment().getDueDate() == null
                ? null : item.getNextRepayment().getDueDate().atStartOfDay();
            result.add(timeline("loan", "贷款还款", item.getOrderNo(), item.getRepaymentStatus(), occurredAt));
        });
        result.sort(Comparator.comparing(SalesmanCustomerLifecycleVO.TimelineItemVO::getOccurredAt,
            Comparator.nullsLast(LocalDateTime::compareTo)).reversed());
        return result.stream().limit(TIMELINE_LIMIT).collect(Collectors.toList());
    }

    private SalesmanCustomerLifecycleVO.TimelineItemVO timeline(String type, String title, String subtitle,
                                                                  String status, LocalDateTime occurredAt) {
        return SalesmanCustomerLifecycleVO.TimelineItemVO.builder().type(type).title(title)
            .subtitle(subtitle).status(status).occurredAt(occurredAt).build();
    }

    private LocalDateTime orderOccurredAt(CarOrder order) {
        if (order == null) return null;
        if (order.getDeliveredTime() != null) return order.getDeliveredTime();
        if (order.getOrderPaidTime() != null) return order.getOrderPaidTime();
        return dateToLocalDateTime(order.getCreateTime());
    }

    private LocalDateTime dateToLocalDateTime(Date value) {
        return value == null ? null : value.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }

    private String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private String accessoryStatus(Integer status) {
        if (status == null) return null;
        return switch (status) {
            case 0 -> "unpaid";
            case 1 -> "processing";
            case 2 -> "completed";
            case 3 -> "canceled";
            default -> String.valueOf(status);
        };
    }

    private String chargingStatus(Integer status) {
        if (status == null) return null;
        return switch (status) {
            case 0 -> "unpaid";
            case 1 -> "charging";
            case 2 -> "completed";
            case 3 -> "canceled";
            default -> String.valueOf(status);
        };
    }

    private String maintenanceStatus(String status) {
        if (status == null) return null;
        return switch (status) {
            case "0" -> "pending";
            case "1" -> "accepted";
            case "2" -> "servicing";
            case "3" -> "completed";
            case "4" -> "canceled";
            default -> status;
        };
    }

    private String rescueStatus(String status) {
        if (status == null) return null;
        return switch (status) {
            case "0" -> "pending";
            case "1" -> "on_the_way";
            case "2" -> "rescuing";
            case "3" -> "completed";
            case "4" -> "canceled";
            default -> status;
        };
    }

    private static final class VehicleSnapshot {
        private final String modelName;
        private final String variantName;
        private final String brand;
        private final String image;
        private final java.time.LocalDate purchaseDate;

        private VehicleSnapshot(String modelName, String variantName, String brand, String image,
                                java.time.LocalDate purchaseDate) {
            this.modelName = modelName;
            this.variantName = variantName;
            this.brand = brand;
            this.image = image;
            this.purchaseDate = purchaseDate;
        }
    }
}
