package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.fasterxml.jackson.databind.JsonNode;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.ruoyi.server.entity.domain.BusinessOutbox;

import com.ruoyi.server.entity.domain.CarInsurancePolicy;

import com.ruoyi.server.entity.domain.CarOrder;

import com.ruoyi.server.entity.domain.CarOrderLicense;

import com.ruoyi.server.entity.domain.OrderDepartmentTask;

import com.ruoyi.server.service.IBusinessOutboxService;

import com.ruoyi.server.enums.CarOrderCurrentStep;

import com.ruoyi.server.enums.CarOrderStatus;

import com.ruoyi.server.enums.PaymentType;

import com.ruoyi.server.mapper.CarInsurancePolicyMapper;

import com.ruoyi.server.mapper.CarOrderLicenseMapper;

import com.ruoyi.server.mapper.DistOrderMapper;

import com.ruoyi.server.mapper.OrderDepartmentTaskMapper;

import com.ruoyi.common.exception.ServiceException;

import com.ruoyi.common.utils.StringUtils;

import com.ruoyi.common.utils.uuid.IdUtils;

import org.springframework.dao.DuplicateKeyException;

import org.springframework.stereotype.Service;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.context.annotation.Lazy;

import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import java.util.List;

import java.util.Map;

import java.util.Objects;

import com.baomidou.mybatisplus.extension.service.IService;

/** OrderDepartmentTask 表的 MyBatis-Plus 服务契约。 */
public interface IDistDepartmentTaskService extends IService<OrderDepartmentTask> {
    void onBusinessEvent(BusinessOutbox event);
    List<OrderDepartmentTask> listOwnerOrderTasks(Long ownerUserId, Long orderId);
    List<OrderDepartmentTask> listAdminOrderTasks(Long orderId);
    void complete(Long orderId, String department, String taskType);
    void markVehicleAllocated(Long orderId, Long vehicleId);
    void unblock(Long orderId, String department, String taskType, String reason);
    void markProcessing(Long orderId, String department, String taskType);
    void markDeliveryDraft(Long orderId);
    void waitForOwnerConfirmation(Long orderId, int revisionNo);
    void reopenDeliveryAfterOwnerRejected(Long orderId, int revisionNo);
    void openLicenseAfterOwnerConfirmation(Long orderId);
    void ensurePurchaseTasks(Long orderId);
}
