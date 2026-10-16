package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.baomidou.mybatisplus.core.metadata.IPage;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import com.ruoyi.server.entity.domain.DistAgentActivation;

import com.ruoyi.server.entity.domain.DistCompany;

import com.ruoyi.server.entity.domain.DistReferralRecord;

import com.ruoyi.server.entity.domain.DistRegionPromotionApplication;

import com.ruoyi.server.entity.domain.DistRegionPromotionApplicationLog;

import com.ruoyi.server.entity.domain.DistStore;

import com.ruoyi.server.entity.domain.DistUser;

import com.ruoyi.server.entity.dto.RegionPromotionApplicationSaveDTO;

import com.ruoyi.server.entity.dto.RegionPromotionApprovalDTO;

import com.ruoyi.server.entity.dto.RegionPromotionConfigDTO;

import com.ruoyi.server.entity.dto.StoreAgentUpgradeApplicationQueryDTO;

import com.ruoyi.server.entity.dto.AppAgentPasswordSetupDTO;

import com.ruoyi.server.entity.dto.AppAgentPasswordSetupSmsDTO;

import com.ruoyi.server.entity.dto.RegionPromotionPasswordSetupDTO;

import com.ruoyi.server.entity.dto.StoreAgentUpgradeAgentAccountDTO;

import com.ruoyi.server.entity.domain.DistContractSignRecord;

import com.ruoyi.server.enums.ContractStatus;

import com.ruoyi.server.enums.DistUserRoleType;

import com.ruoyi.server.enums.DistUserLevel;

import com.ruoyi.server.mapper.DistRegionPromotionApplicationLogMapper;

import com.ruoyi.server.mapper.DistRegionPromotionApplicationMapper;

import com.ruoyi.server.entity.vo.StoreAgentUpgradeApplicationVO;

import com.ruoyi.server.entity.vo.RegionPromotionApprovalResultVO;

import com.ruoyi.server.entity.vo.StoreAgentUpgradeAgentAccountVO;

import com.ruoyi.server.mapper.DistAgentActivationMapper;

import com.ruoyi.common.core.redis.RedisCache;

import com.ruoyi.extend.service.AliyunSmsService;

import com.ruoyi.common.exception.ServiceException;

import com.ruoyi.common.utils.SecurityUtils;

import com.ruoyi.system.domain.SysConfig;

import com.ruoyi.system.service.ISysConfigService;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;

import org.slf4j.LoggerFactory;

import org.springframework.dao.DuplicateKeyException;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

import java.util.Comparator;

import java.util.Date;

import java.util.ArrayList;

import java.util.HashSet;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import java.util.Objects;

import java.util.Set;

import java.util.UUID;

import java.util.concurrent.TimeUnit;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistRegionPromotionApplication 表的 MyBatis-Plus 服务契约。 */
public interface IDistRegionPromotionApplicationService extends IService<DistRegionPromotionApplication> {
    String DISTRICT = "district";
    String CITY = "city";
    String PROVINCE = "province";
    String PENDING = "pending";
    String APPROVED = "approved";
    String REJECTED = "rejected";
    String CANCELLED = "cancelled";
    String INVALIDATED = "invalidated";
    String APPROVED_PENDING_SIGN = "approved_pending_sign";
    String SIGNING = "signing";
    String SIGN_FAILED = "sign_failed";
    String SIGNED_PENDING_PASSWORD = "signed_pending_password";
    String EFFECTIVE = "effective";
    RegionPromotionConfigDTO getConfig();
    void saveConfig(RegionPromotionConfigDTO config);
    Map<String, Object> overview(Long userId);
    DistRegionPromotionApplication submit(Long userId, RegionPromotionApplicationSaveDTO dto);
    void cancel(Long userId, Long applicationId);
    void cancel(Long userId, Long applicationId, String reason);
    void cancelByAdmin(Long applicationId, String reason);
    RegionPromotionApprovalResultVO approve(Long applicationId, RegionPromotionApprovalDTO dto);
    StoreAgentUpgradeAgentAccountVO createAgentAccount(Long applicationId, StoreAgentUpgradeAgentAccountDTO dto);
    void completeContractSigning(DistContractSignRecord contract);
    void markContractPrepared(Long applicationId, Long contractRecordId);
    void clearUnstartedContractBinding(Long applicationId, Long contractRecordId);
    void markContractSigning(Long applicationId, Long contractRecordId);
    void markContractSignFailed(Long applicationId, Long contractRecordId, String contractStatus, String reason);
    void resetContractForAdminRebuild(Long applicationId, Long contractRecordId, Long operatorId, String reason);
    void setupPasswordByStore(Long storeUserId, Long applicationId, RegionPromotionPasswordSetupDTO dto);
    void reject(Long applicationId, String reason);
    DistRegionPromotionApplication requireApplication(Long id);
    List<DistRegionPromotionApplication> listApplications(String status, String targetLevel);
    IPage<StoreAgentUpgradeApplicationVO> listApplicationOverviews(String status, String targetLevel, Integer pageNum, Integer pageSize);
    IPage<StoreAgentUpgradeApplicationVO> listStoreAgentUpgradeApplications(StoreAgentUpgradeApplicationQueryDTO query);
    Map<String, Object> storeAgentUpgradeDetail(Long applicationId);
    Map<String, Object> bindingOptions(Long applicationId);
    DistRegionPromotionApplication repairAndValidateContractBinding(Long applicationId, java.util.function.BooleanSupplier hasExternalEvidence);
    boolean isRegionSetupToken(String token);
    void sendSetupSms(AppAgentPasswordSetupSmsDTO dto);
    void setupPassword(AppAgentPasswordSetupDTO dto);
}
