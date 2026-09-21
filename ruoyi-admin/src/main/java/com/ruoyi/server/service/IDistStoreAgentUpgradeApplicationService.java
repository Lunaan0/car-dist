package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistAgentActivation;

import com.ruoyi.server.entity.domain.DistCompany;

import com.ruoyi.server.entity.domain.DistStore;

import com.ruoyi.server.entity.domain.DistStoreAgentUpgradeApplication;

import com.ruoyi.server.entity.domain.DistStoreAgentUpgradeApplicationLog;

import com.ruoyi.server.entity.domain.DistUser;

import com.ruoyi.server.entity.dto.StoreAgentUpgradeApplyDTO;

import com.ruoyi.server.entity.dto.StoreAgentUpgradeApprovalDTO;

import com.ruoyi.server.entity.dto.AppAgentPasswordSetupDTO;

import com.ruoyi.server.entity.dto.AppAgentPasswordSetupSmsDTO;

import com.ruoyi.server.enums.DistUserLevel;

import com.ruoyi.server.enums.DistUserRoleType;

import com.ruoyi.server.mapper.DistAgentActivationMapper;

import com.ruoyi.server.mapper.DistCompanyMapper;

import com.ruoyi.server.mapper.DistStoreAgentUpgradeApplicationMapper;

import com.ruoyi.server.mapper.DistStoreAgentUpgradeApplicationLogMapper;

import com.ruoyi.server.service.IDistStoreService;

import com.ruoyi.server.service.IDistUserService;

import com.ruoyi.common.exception.ServiceException;

import com.ruoyi.common.utils.SecurityUtils;

import com.ruoyi.system.service.ISysConfigService;

import com.ruoyi.common.core.redis.RedisCache;

import com.ruoyi.extend.service.AliyunSmsService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import org.springframework.transaction.support.TransactionSynchronization;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import java.util.UUID;

import java.util.concurrent.TimeUnit;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistStoreAgentUpgradeApplication 表的 MyBatis-Plus 服务契约。 */
public interface IDistStoreAgentUpgradeApplicationService extends IService<DistStoreAgentUpgradeApplication> {
    String PENDING = "pending";
    String APPROVED = "approved";
    String REJECTED = "rejected";
    String CANCELLED = "cancelled";
    Map<String, Object> overview(Long userId);
    DistStoreAgentUpgradeApplication submit(Long userId, StoreAgentUpgradeApplyDTO dto);
    void cancel(Long userId, Long id);
    List<DistStoreAgentUpgradeApplication> listByStore(Long storeId);
    List<DistStoreAgentUpgradeApplication> list(String status);
    List<DistStoreAgentUpgradeApplication> list(String status, String phone);
    Map<String, Object> page(String status, String phone, int pageNum, int pageSize);
    Map<String, Object> detail(Long id);
    Map<String, Object> options(String targetLevel);
    void approve(Long operatorId, Long id, StoreAgentUpgradeApprovalDTO dto);
    void sendSetupSms(AppAgentPasswordSetupSmsDTO dto);
    void resendSetupSms(Long applicationId);
    void setupPassword(AppAgentPasswordSetupDTO dto);
    void reject(Long operatorId, Long id, String reason);
}
