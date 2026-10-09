package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.server.enums.DistUserRoleType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/** 统一门店交车人员候选和资格校验，保证后台、门店与最终交付收口使用相同口径。 */
@Service
@RequiredArgsConstructor
public class StoreDeliveryEmployeeService {
    private final IDistUserService distUserService;
    private final IDistStoreEmploymentService storeEmploymentService;

    public List<OrderDeliveryEmployeeOptionVO> listDeliveryEmployeeOptions(Long storeId) {
        if (storeId == null) return List.of();

        LinkedHashSet<Long> employeeIds = new LinkedHashSet<>(
            storeEmploymentService.listEffectiveEmployeeUserIds(storeId));
        distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getStoreId, storeId)
            .eq(DistUser::getIsStoreEmployee, true)
            .and(wrapper -> wrapper.ne(DistUser::getStatus, true).or().isNull(DistUser::getStatus))
            .and(wrapper -> wrapper.ne(DistUser::getJobStatus, "left").or().isNull(DistUser::getJobStatus)))
            .stream().map(DistUser::getId).filter(Objects::nonNull).forEach(employeeIds::add);
        distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getStoreId, storeId)
            .eq(DistUser::getRoleType, DistUserRoleType.STORE)
            .and(wrapper -> wrapper.ne(DistUser::getStatus, true).or().isNull(DistUser::getStatus))
            .and(wrapper -> wrapper.ne(DistUser::getJobStatus, "left").or().isNull(DistUser::getJobStatus)))
            .stream().map(DistUser::getId).filter(Objects::nonNull).forEach(employeeIds::add);
        if (employeeIds.isEmpty()) return List.of();

        return distUserService.listByIds(employeeIds).stream()
            .filter(employee -> isEligible(employee, storeId))
            .map(employee -> new OrderDeliveryEmployeeOptionVO(employee.getId(),
                employeeName(employee), employee.getRoleType() == DistUserRoleType.STORE ? "门店店主" : "门店员工"))
            .sorted(Comparator.comparing(OrderDeliveryEmployeeOptionVO::getName,
                Comparator.nullsLast(String::compareTo)))
            .toList();
    }

    public boolean isEligibleDeliveryEmployee(Long userId, Long storeId) {
        if (userId == null || storeId == null) return false;
        return isEligible(distUserService.getById(userId), storeId);
    }

    private boolean isEligible(DistUser employee, Long storeId) {
        if (employee == null || !Objects.equals(employee.getStoreId(), storeId)
            || Boolean.TRUE.equals(employee.getStatus())
            || "left".equalsIgnoreCase(employee.getJobStatus())) {
            return false;
        }
        return employee.getRoleType() == DistUserRoleType.STORE
            || storeEmploymentService.isEffectiveEmployee(employee.getId(), storeId)
            || Boolean.TRUE.equals(employee.getIsStoreEmployee());
    }

    private String employeeName(DistUser employee) {
        if (employee.getRealName() != null && !employee.getRealName().isBlank()) return employee.getRealName();
        if (employee.getUsername() != null && !employee.getUsername().isBlank()) return employee.getUsername();
        return "门店员工";
    }
}