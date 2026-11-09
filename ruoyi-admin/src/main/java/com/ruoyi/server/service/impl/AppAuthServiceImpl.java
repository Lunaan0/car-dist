package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.ruoyi.server.config.AppAuthSmsCodeProperties;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.*;
import com.ruoyi.server.entity.vo.AppLoginVo;
import com.ruoyi.server.entity.vo.AppLoginAccountOptionVO;
import com.ruoyi.server.entity.vo.AppRegistrationStoreVO;
import com.ruoyi.server.entity.vo.AppPasswordResetChallengeVO;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.IdCardType;
import com.ruoyi.server.enums.RegistrationAuditStatus;
import com.ruoyi.server.utils.AppPhoneRegionSupport;
import com.ruoyi.server.service.AppTokenService;
import com.ruoyi.server.service.IAppAuthService;
import com.ruoyi.server.service.AppAvatarService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IDistCompanyService;
import com.ruoyi.server.service.PromotionCodeService;
import com.ruoyi.server.service.DistributorEligibilityService;
import com.ruoyi.server.service.OwnerSalesmanAttributionService;
import com.ruoyi.server.service.StorePersonnelApplicationNotificationService;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.impl.AliyunPhoneAuthService;
import com.ruoyi.extend.model.AliyunSmsSendResult;
import com.ruoyi.extend.service.AliyunSmsService;
import com.ruoyi.extend.service.impl.WeChatService;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.MapService;
import com.ruoyi.extend.entity.vo.GaodeIpLocationVo;
import com.ruoyi.common.utils.ip.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

@Slf4j
@Service
public class AppAuthServiceImpl implements IAppAuthService {

    private static final int PASSWORD_MIN_LENGTH = 6;
    private static final int PASSWORD_MAX_LENGTH = 20;
    private static final int SMS_CODE_MAX_FAILED_ATTEMPTS = 5;
    private static final SecureRandom SMS_CODE_RANDOM = new SecureRandom();
    private static final String SCENE_REGISTER = "app_register";
    private static final String SCENE_PASSWORD_RESET = "app_password_reset";
    private static final String SCENE_UPDATE_PHONE = "app_update_phone";
    private static final String SCENE_WECHAT_MOBILE_BIND = "app_wechat_mobile_bind";
    private static final String WECHAT_CHANNEL_MINI_PROGRAM = "MINI_PROGRAM";
    private static final String WECHAT_CHANNEL_MOBILE_APP = "MOBILE_APP";
    private static final String MOBILE_PENDING_AUTH_PREFIX = "app:wechat:mobile:pending:";
    private static final String MOBILE_REGISTRATION_PREFIX = "app:wechat:mobile:registration:";
    private static final String LOGIN_TYPE_WECHAT = "WECHAT";
    private static final String LOGIN_TYPE_PASSWORD = "PASSWORD";
    private static final List<DistUserRoleType> PASSWORD_LOGIN_ROLE_TYPES = List.of(
            DistUserRoleType.SALESMAN,
            DistUserRoleType.STORE,
            DistUserRoleType.DISTRICT_AGENT,
            DistUserRoleType.CITY_AGENT,
            DistUserRoleType.PROVINCE_AGENT,
            DistUserRoleType.ADMIN
    );
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");
    private static final int MAX_WECHAT_AVATAR_BYTES = 2 * 1024 * 1024;
    private static final String PASSWORD_RESET_CHALLENGE_PREFIX = "app:password:reset:challenge:";
    private static final String PASSWORD_RESET_LOCK_PREFIX = "app:password:reset:lock:";

    private final WeChatService weChatService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final AppAvatarService appAvatarService;
    private final AppTokenService appTokenService;
    private final RedisCache redisCache;
    private final AliyunPhoneAuthService aliyunPhoneAuthService;
    private final AliyunSmsService aliyunSmsService;
    private final AppAuthSmsCodeProperties smsCodeProperties;
    /** 注册 IP 归属地固定使用高德 Bean，但业务代码只依赖地图服务接口。 */
    private final MapService gaodeMapService;
    private final PromotionCodeService promotionCodeService;
    private final DistributorEligibilityService distributorEligibilityService;
    private final OwnerSalesmanAttributionService ownerSalesmanAttributionService;
    private final StorePersonnelApplicationNotificationService personnelApplicationNotificationService;

    @Autowired(required = false)
    private ObjectStorageService objectStorageService;
    @Autowired(required = false)
    private S3ObjectStorageProperties storageProperties;

    /**
     * 登录候选只在账号区域字段缺失时读取主体主数据，使用可选注入保持旧测试构造器和历史部署兼容。
     */
    @Autowired(required = false)
    private IDistCompanyService distCompanyService;

    @Autowired
    public AppAuthServiceImpl(WeChatService weChatService,
                              IDistUserService distUserService,
                              IDistStoreService distStoreService,
                              AppAvatarService appAvatarService,
                              AppTokenService appTokenService,
                              RedisCache redisCache,
                              AliyunPhoneAuthService aliyunPhoneAuthService,
                              AliyunSmsService aliyunSmsService,
                              AppAuthSmsCodeProperties smsCodeProperties,
                              @Qualifier("gaodeMapService") MapService gaodeMapService,
                              PromotionCodeService promotionCodeService,
                              DistributorEligibilityService distributorEligibilityService,
                              OwnerSalesmanAttributionService ownerSalesmanAttributionService,
                              StorePersonnelApplicationNotificationService personnelApplicationNotificationService) {
        this.weChatService = weChatService;
        this.distUserService = distUserService;
        this.distStoreService = distStoreService;
        this.appAvatarService = appAvatarService;
        this.appTokenService = appTokenService;
        this.redisCache = redisCache;
        this.aliyunPhoneAuthService = aliyunPhoneAuthService;
        this.aliyunSmsService = aliyunSmsService;
        this.smsCodeProperties = smsCodeProperties;
        this.gaodeMapService = gaodeMapService;
        this.promotionCodeService = promotionCodeService;
        this.distributorEligibilityService = distributorEligibilityService;
        this.ownerSalesmanAttributionService = ownerSalesmanAttributionService;
        this.personnelApplicationNotificationService = personnelApplicationNotificationService;
    }

    /**
     * App 统一登录入口。
     * 登录方式优先由 type 显式指定，同时兼容旧前端 loginType；两者都未传时按 code 或手机号密码字段自动识别。
     * 这里使用策略分发，后续接入短信登录、验证码登录等新方式时，只需要新增策略并加入列表。
     */
    @Override
    public AppLoginVo login(AppLoginDTO dto) {
        if (dto == null) {
            throw new ServiceException("登录参数不能为空");
        }
        return resolveLoginStrategy(dto).login(dto);
    }

    @Override
    public AppLoginVo selectLoginAccount(AppLoginSelectDTO dto) {
        if (dto == null || StringUtils.isEmpty(dto.getLoginChallengeToken()) || dto.getUserId() == null) {
            throw new ServiceException("登录选择参数不能为空");
        }
        String key = "app:login:challenge:" + dto.getLoginChallengeToken();
        List<Long> userIds = redisCache.getCacheObject(key);
        if (userIds == null || !userIds.contains(dto.getUserId())) throw new ServiceException("登录选择已过期，请重新登录");
        DistUser user = distUserService.getById(dto.getUserId());
        if (!isStoreOrAgent(user)) throw new ServiceException("该账号不支持此登录入口");
        ensureDistUserEnabled(user); ensurePasswordLoginAllowed(user);
        redisCache.deleteObject(key);
        return buildLoginVo(user, user.getRoleType().getCode());
    }

    /**
     * 注册页只展示可申请加入的启用门店，避免把门店合同、代理关系等经营字段暴露给未登录用户。
     */
    @Override
    public List<AppRegistrationStoreVO> listSalesmanRegistrationStores() {
        return distStoreService.listNationalSalesStores().stream().map(store -> {
            AppRegistrationStoreVO result = new AppRegistrationStoreVO();
            result.setId(store.getId());
            result.setStoreName(store.getStoreName());
            result.setLocation(store.getLocation());
            return result;
        }).toList();
    }

    private AppLoginStrategy resolveLoginStrategy(AppLoginDTO dto) {
        String loginType = normalizeLoginType(dto);
        AppLoginStrategy[] strategies = new AppLoginStrategy[] {
                new WechatLoginStrategy(),
                new PhonePasswordLoginStrategy()
        };
        for (AppLoginStrategy strategy : strategies) {
            if (strategy.supports(loginType)) {
                return strategy;
            }
        }
        throw new ServiceException("不支持的登录方式");
    }

    private String normalizeLoginType(AppLoginDTO dto) {
        if (StringUtils.isNotEmpty(dto.getType())) {
            return dto.getType().trim().toUpperCase();
        }
        if (StringUtils.isNotEmpty(dto.getLoginType())) {
            return dto.getLoginType().trim().toUpperCase();
        }
        return StringUtils.isNotEmpty(dto.getCode()) ? LOGIN_TYPE_WECHAT : LOGIN_TYPE_PASSWORD;
    }

    private interface AppLoginStrategy {
        boolean supports(String loginType);

        AppLoginVo login(AppLoginDTO dto);
    }

    private class WechatLoginStrategy implements AppLoginStrategy {
        @Override
        public boolean supports(String loginType) {
            return LOGIN_TYPE_WECHAT.equals(loginType);
        }

        @Override
        public AppLoginVo login(AppLoginDTO dto) {
            return loginByWechatCode(normalizeRequiredText(dto.getCode(), "微信登录code不能为空"), dto);
        }
    }

    private class PhonePasswordLoginStrategy implements AppLoginStrategy {
        @Override
        public boolean supports(String loginType) {
            return LOGIN_TYPE_PASSWORD.equals(loginType);
        }

        @Override
        public AppLoginVo login(AppLoginDTO dto) {
            String phone = normalizeRequiredPhone(resolvePhoneLoginAccount(dto));
            String password = normalizeRequiredText(dto.getPassword(), "密码不能为空");
            List<DistUser> matchedUsers = distUserService.list(
                    new LambdaQueryWrapper<DistUser>()
                            .eq(DistUser::getPhone, phone)
                            // 普通车主和组织成员可能使用同一手机号；密码入口只查询后台创建的组织账号，
                            // 必须在查询阶段先排除车主记录，不能在取到任意一条记录后再碰运气校验密码。
                            .in(DistUser::getRoleType, PASSWORD_LOGIN_ROLE_TYPES)
            );
            if (matchedUsers == null || matchedUsers.isEmpty()) {
                throw new ServiceException("该手机号未注册可登录的组织账号");
            }
            // 以手机号和密码的组合确定具体组织账号；同手机号但密码不同的账号可以分别登录。
            List<DistUser> verifiedUsers = matchedUsers.stream()
                    .filter(user -> matchesDistUserPassword(password, user.getPassword())).toList();
            if (verifiedUsers.isEmpty()) {
                throw new ServiceException("手机号或密码错误");
            }
            DistUser passwordUser = verifiedUsers.get(0);
            ensureDistUserEnabled(passwordUser);
            ensurePasswordLoginAllowed(passwordUser);
            if (verifiedUsers.size() > 1 && shouldSelectAccount(verifiedUsers)) {
                List<DistUser> selectableUsers = verifiedUsers.stream().filter(AppAuthServiceImpl.this::isStoreOrAgent).toList();
                AppLoginVo selection = new AppLoginVo();
                selection.setNeedAccountSelection(true);
                String challenge = UUID.randomUUID().toString().replace("-", "");
                redisCache.setCacheObject("app:login:challenge:" + challenge,
                        selectableUsers.stream().map(DistUser::getId).toList(), 5, TimeUnit.MINUTES);
                selection.setLoginChallengeToken(challenge);
                selection.setAccountOptions(selectableUsers.stream().map(AppAuthServiceImpl.this::toLoginOption).toList());
                return selection;
            }
            // 手机号和密码都相同仍无法唯一确定账号，不能依赖数据库返回顺序随机登录。
            if (verifiedUsers.size() > 1) {
                throw new ServiceException("该手机号和密码对应多个组织账号，请联系管理员处理");
            }
            return buildLoginVo(passwordUser, passwordUser.getRoleType().getCode());
        }
    }

    private boolean shouldSelectAccount(List<DistUser> users) {
        return users.stream().anyMatch(u -> u.getRoleType() == DistUserRoleType.STORE)
                && users.stream().anyMatch(this::isAgent);
    }

    private boolean isAgent(DistUser user) {
        return user != null && (user.getRoleType() == DistUserRoleType.DISTRICT_AGENT
                || user.getRoleType() == DistUserRoleType.CITY_AGENT || user.getRoleType() == DistUserRoleType.PROVINCE_AGENT);
    }

    private boolean isStoreOrAgent(DistUser user) {
        return user != null && (user.getRoleType() == DistUserRoleType.STORE || isAgent(user));
    }

    private AppLoginAccountOptionVO toLoginOption(DistUser user) {
        AppLoginAccountOptionVO option = new AppLoginAccountOptionVO();
        option.setUserId(user.getId()); option.setDisplayName(StringUtils.defaultIfEmpty(user.getRealName(), user.getUsername()));
        option.setRoleType(user.getRoleType().getCode()); option.setRoleName(loginRoleName(user.getRoleType())); option.setPhone(maskPhone(user.getPhone()));
        if (user.getStoreId() != null) { DistStore store = distStoreService.getById(user.getStoreId()); if (store != null) option.setStoreName(store.getStoreName()); }
        if (isAgent(user)) {
            option.setRegionName(resolveAgentRegion(user));
        }
        return option;
    }

    private String loginRoleName(DistUserRoleType roleType) {
        if (roleType == DistUserRoleType.STORE) return "店长";
        return roleType == null ? "" : roleType.getMessage();
    }

    /**
     * 代理区域优先使用账号快照；账号历史数据未同步区域时，再回退到绑定主体主数据。
     */
    private String resolveAgentRegion(DistUser user) {
        String province = StringUtils.trimToEmpty(user.getProvinceName());
        String city = StringUtils.trimToEmpty(user.getCityName());
        String district = StringUtils.trimToEmpty(user.getDistrictName());
        boolean regionIncomplete = StringUtils.isEmpty(province)
                || (user.getRoleType() != DistUserRoleType.PROVINCE_AGENT && StringUtils.isEmpty(city))
                || (user.getRoleType() == DistUserRoleType.DISTRICT_AGENT && StringUtils.isEmpty(district));
        if (regionIncomplete
                && distCompanyService != null) {
            try {
                var company = distCompanyService.resolveForUser(user.getId());
                if (company != null) {
                    province = StringUtils.defaultIfEmpty(province, StringUtils.trimToEmpty(company.getProvinceName()));
                    city = StringUtils.defaultIfEmpty(city, StringUtils.trimToEmpty(company.getCityName()));
                    district = StringUtils.defaultIfEmpty(district, StringUtils.trimToEmpty(company.getDistrictName()));
                }
            } catch (RuntimeException ignored) {
                // 候选列表展示不能阻断登录；缺失主体时由明确的待完善文案兜底。
            }
        }
        List<String> parts = new ArrayList<>();
        if (StringUtils.isNotEmpty(province)) parts.add(province);
        if (user.getRoleType() != DistUserRoleType.PROVINCE_AGENT && StringUtils.isNotEmpty(city)) parts.add(city);
        if (user.getRoleType() == DistUserRoleType.DISTRICT_AGENT && StringUtils.isNotEmpty(district)) parts.add(district);
        return parts.isEmpty() ? "代理区域待完善" : String.join(" / ", parts);
    }

    private String maskPhone(String phone) {
        if (StringUtils.isEmpty(phone) || phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private AppLoginVo loginByWechatCode(String code, AppLoginDTO dto) {
        String channel = resolveWechatChannel(dto.getWechatChannel());
        if (WECHAT_CHANNEL_MOBILE_APP.equals(channel)) {
            return loginByMobileAppWechatCode(code, dto);
        }
        WeChatService.WeChatSession session = weChatService.code2session(code);
        String openid = session.getOpenid();

        DistUser distUser = distUserService.getOne(
                new LambdaQueryWrapper<DistUser>().eq(DistUser::getOpenid, openid));

        AppLoginVo vo = new AppLoginVo();
        if (distUser == null) {
            vo.setNeedRegister(true);
            vo.setOpenid(openid);
            return vo;
        }

        ensureWechatLoginAllowed(distUser);
        // 微信一键登录是车主小程序的身份入口。clientType 来自请求体，不能作为
        // 组织账号登录授权依据，否则调用方只需伪造 SALESMAN 即可绕过车主端隔离。
        // 业务员和门店仍通过手机号密码登录，其权限边界由该独立登录分支保证。
        ensureWechatOwner(distUser);
        return buildLoginVo(distUser, DistUserRoleType.OWNER.getCode());
    }

    /**
     * 移动 App openid 与小程序 openid 不能混用。首次登录只生成短时凭证，必须先用短信证明手机号归属。
     */
    private AppLoginVo loginByMobileAppWechatCode(String code, AppLoginDTO dto) {
        WeChatService.WeChatSession session = weChatService.mobileAppCode2session(code);
        applyClientWechatProfileHint(session, dto);
        DistUser distUser = distUserService.getOne(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getWechatAppOpenid, session.getOpenid()));
        if (distUser != null) {
            ensureWechatLoginAllowed(distUser);
            ensureWechatOwner(distUser);
            return buildLoginVo(distUser, DistUserRoleType.OWNER.getCode());
        }
        String pendingToken = UUID.randomUUID().toString().replace("-", "");
        redisCache.setCacheObject(MOBILE_PENDING_AUTH_PREFIX + pendingToken,
                new MobileWechatIdentity(session.getOpenid(), session.getUnionid(), session.getWechatNickname(),
                        session.getWechatAvatarUrl(), session.isProfileAuthorized()), 10, TimeUnit.MINUTES);
        AppLoginVo vo = new AppLoginVo();
        vo.setNeedBind(true);
        vo.setPendingAuthToken(pendingToken);
        return vo;
    }

    /**
     * App SDK 的用户资料授权是可选的。OAuth 服务端资料优先；只有 openid 与本次登录一致时，
     * 才接受客户端作为降级提示，避免客户端伪造其他微信账号的昵称或头像。
     */
    private void applyClientWechatProfileHint(WeChatService.WeChatSession session, AppLoginDTO dto) {
        if (session == null || dto == null || StringUtils.isEmpty(dto.getWechatOpenid())
                || !session.getOpenid().equals(dto.getWechatOpenid().trim())) {
            return;
        }
        if (StringUtils.isEmpty(session.getWechatNickname()) && StringUtils.isNotEmpty(dto.getWechatNickname())) {
            session.setWechatNickname(dto.getWechatNickname().trim());
        }
        if (StringUtils.isEmpty(session.getWechatAvatarUrl()) && StringUtils.isNotEmpty(dto.getWechatAvatarUrl())) {
            session.setWechatAvatarUrl(dto.getWechatAvatarUrl().trim());
        }
        if (StringUtils.isNotEmpty(dto.getWechatNickname()) || StringUtils.isNotEmpty(dto.getWechatAvatarUrl())) {
            session.setProfileAuthorized(true);
        }
    }

    private String resolveWechatChannel(String requestedChannel) {
        String configured = weChatService.getLoginMode();
        String channel = StringUtils.defaultIfEmpty(requestedChannel, WECHAT_CHANNEL_MINI_PROGRAM).trim().toUpperCase();
        if (!WECHAT_CHANNEL_MINI_PROGRAM.equals(channel) && !WECHAT_CHANNEL_MOBILE_APP.equals(channel)) {
            throw new ServiceException("不支持的微信登录渠道");
        }
        if ("miniprogram".equals(configured) && !WECHAT_CHANNEL_MINI_PROGRAM.equals(channel)) {
            throw new ServiceException("当前仅允许微信小程序登录");
        }
        if ("mobile_app".equals(configured) && !WECHAT_CHANNEL_MOBILE_APP.equals(channel)) {
            throw new ServiceException("当前仅允许移动 App 微信登录");
        }
        return channel;
    }

    /**
     * 微信登录只面向车主账号。账号角色属于服务端数据，不能由调用方传入的客户端类型决定。
     */
    private void ensureWechatOwner(DistUser distUser) {
        if (distUser.getRoleType() != DistUserRoleType.OWNER
                && !Boolean.TRUE.equals(distUser.getOwnerWechatEnabled())) {
            throw new ServiceException("当前账号属于业务员或门店，请使用业务员端登录");
        }
    }

    /** 晋升账号的业务员任职状态不应阻断其原有车主微信入口。 */
    private void ensureWechatLoginAllowed(DistUser distUser) {
        if (distUser == null) {
            throw new ServiceException("App用户不存在");
        }
        if (Boolean.TRUE.equals(distUser.getStatus())) {
            throw new ServiceException("账号已被停用");
        }
        // 港澳台实名资料走人工审核：未通过前一律禁止微信登录（openid 命中也不能拿到 token）。
        String auditStatus = RegistrationAuditStatus.normalize(distUser.getAuditStatus());
        if (RegistrationAuditStatus.PENDING.getCode().equals(auditStatus)) {
            throw new ServiceException("实名资料审核中，请等待管理员审核后再登录");
        }
        if (RegistrationAuditStatus.REJECTED.getCode().equals(auditStatus)) {
            String remark = distUser.getAuditRemark() == null ? "" : distUser.getAuditRemark().trim();
            throw new ServiceException("实名审核未通过：" + (remark.isEmpty() ? "请联系客服补充资料" : remark));
        }
        ensureWechatOwner(distUser);
    }

    private String resolvePhoneLoginAccount(AppLoginDTO dto) {
        if (StringUtils.isNotEmpty(dto.getPhone())) {
            return dto.getPhone();
        }
        return dto.getUsername();
    }

    private boolean matchesDistUserPassword(String rawPassword, String encodedPassword) {
        if (StringUtils.isEmpty(encodedPassword)) {
            return false;
        }
        try {
            return SecurityUtils.matchesPassword(rawPassword, encodedPassword);
        } catch (IllegalArgumentException ex) {
            log.warn("dist_user 密码不是有效 BCrypt 密文，拒绝本次手机号密码登录");
            return false;
        }
    }

    private void ensurePasswordLoginAllowed(DistUser distUser) {
        // 查询条件已经排除了普通用户；这里复用同一角色集合做防御性校验，避免两处口径再次分叉。
        if (!PASSWORD_LOGIN_ROLE_TYPES.contains(distUser.getRoleType())) {
            throw new ServiceException("该账号不支持手机号密码登录");
        }
        if (StringUtils.isNotEmpty(distUser.getJobStatus()) && !"active".equals(distUser.getJobStatus())) {
            if ("pending".equals(distUser.getJobStatus())) {
                throw new ServiceException("业务员申请待门店同意，暂不能登录");
            }
            if ("pending_contract".equals(distUser.getJobStatus())) {
                throw new ServiceException("门店已通过申请，请先在车主端签署门店合作协议");
            }
            throw new ServiceException("账号当前不在岗，无法登录");
        }
    }

    private void ensureDistUserEnabled(DistUser distUser) {
        if (distUser == null) {
            throw new ServiceException("App用户不存在");
        }
        if ("rejected".equals(distUser.getJobStatus())) {
            throw new ServiceException("业务员申请已被门店拒绝，请联系门店后重新申请");
        }
        if (Boolean.TRUE.equals(distUser.getStatus())) {
            if (distUser.getRoleType() == DistUserRoleType.DISTRICT_AGENT
                    || distUser.getRoleType() == DistUserRoleType.CITY_AGENT
                    || distUser.getRoleType() == DistUserRoleType.PROVINCE_AGENT) {
                if ("pending_contract".equals(distUser.getJobStatus())) {
                    throw new ServiceException("资格已审核通过，请使用原申请门店账号签署经营协议后再登录");
                }
                if ("pending_password".equals(distUser.getJobStatus())) {
                    throw new ServiceException("经营协议已签署，请使用原申请门店账号设置代理密码后再登录");
                }
            }
            throw new ServiceException("账号已被停用");
        }
    }

    private AppLoginVo buildLoginVo(DistUser distUser) {
        return buildLoginVo(distUser,
                distUser.getRoleType() == null ? null : distUser.getRoleType().getCode());
    }

    private AppLoginVo buildLoginVo(DistUser distUser, String appRole) {
        AppLoginUser loginUser = new AppLoginUser();
        loginUser.setDistUserId(distUser.getId());
        loginUser.setDistUser(distUser);
        loginUser.setAppRole(appRole);
        // 数据库保存的是最近一次成功登录。本次签发 token 前先把旧值放入会话快照，
        // 后续刷新 token 只延长有效期，不会把页面所需的“上次登录”覆盖成本次时间。
        Date previousLoginTime = distUser.getLastLoginTime();
        loginUser.setPreviousLoginTime(previousLoginTime == null ? null : previousLoginTime.getTime());

        AppLoginVo vo = new AppLoginVo();
        String token = appTokenService.createToken(loginUser);
        recordSuccessfulLogin(distUser.getId(), token);
        vo.setToken(token);
        vo.setNeedRegister(false);
        vo.setPendingApproval(false);
        vo.setAppRole(appRole);
        // 登录响应与 token 内部快照分离：前者只允许携带脱敏实名，后者仍保留服务端业务需要的完整字段。
        vo.setDistUser(toSafeAppUser(distUser));
        return vo;
    }

    /** 构建 App 登录安全副本，避免 DistUser 直接序列化泄露未脱敏实名。 */
    private DistUser toSafeAppUser(DistUser source) {
        if (source == null) {
            return null;
        }
        DistUser safe = new DistUser();
        org.springframework.beans.BeanUtils.copyProperties(source, safe);
        if (StringUtils.isNotEmpty(source.getRealName())) {
            safe.setRealName(com.ruoyi.server.utils.AppIdentityProfileSupport.maskName(source.getRealName()));
        }
        // DistUser 仍作为历史兼容字段返回，但登录响应不能携带任何可用于鉴权或还原实名的值。
        // 这些字段即使当前实体使用了 @JsonIgnore，也在安全副本中主动清空，避免后续序列化配置变化造成泄露。
        safe.setIdCardNo(null);
        safe.setPassword(null);
        safe.setOpenid(null);
        safe.setWechatAppOpenid(null);
        safe.setWechatUnionid(null);
        return safe;
    }

    /**
     * token 签发完成后持久化本次登录时间，供下一次登录读取。
     *
     * <p>登录时间属于账号安全数据，写入失败时不能继续返回一个看似成功的登录结果。
     * 此时同步撤销刚签发的 token，避免客户端拿到可用 token、数据库却缺少审计时间。</p>
     */
    private void recordSuccessfulLogin(Long distUserId, String token) {
        DistUser loginRecord = new DistUser();
        loginRecord.setId(distUserId);
        loginRecord.setLastLoginTime(new Date());
        if (!distUserService.updateById(loginRecord)) {
            appTokenService.removeToken(token);
            throw new ServiceException("登录时间记录失败，请稍后重试");
        }
    }

    private String normalizeRequiredText(String value, String message) {
        if (StringUtils.isEmpty(value)) {
            throw new ServiceException(message);
        }
        String normalizedValue = value.trim();
        if (StringUtils.isEmpty(normalizedValue)) {
            throw new ServiceException(message);
        }
        return normalizedValue;
    }

    private String encodeRequiredPassword(String password) {
        String normalizedPassword = normalizeRequiredText(password, "密码不能为空");
        if (normalizedPassword.length() < PASSWORD_MIN_LENGTH || normalizedPassword.length() > PASSWORD_MAX_LENGTH) {
            throw new ServiceException("密码长度必须在6到20位之间");
        }
        return SecurityUtils.encryptPassword(normalizedPassword);
    }

    /**
     * 微信新用户注册。
     * 手机号可以通过本地校验的短信验证码核验，也可以通过号码认证 accessToken 直接取号；
     * 两种方式最终都归一成 verifiedPhone，后续创建 dist_user 时只使用已验真的手机号。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppLoginVo register(AppRegisterDTO dto) {
        return register(dto, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppLoginVo register(AppRegisterDTO dto, HttpServletRequest request) {
        // 港澳台手机号无国内短信通道，且实名需人工审核，自助注册仅开放车主微信入口；组织账号由后台创建。
        if (!AppPhoneRegionSupport.isMainland(AppPhoneRegionSupport.parseRegion(dto == null ? null : dto.getPhoneRegion()))) {
            throw new ServiceException("港澳台手机号暂仅支持微信登录注册车主账号");
        }
        String verifiedPhone = resolveVerifiedPhone(
                SCENE_REGISTER,
                dto.getPhone(),
                dto.getSmsCode(),
                dto.getPhoneAuthAccessToken());
        ensurePhoneAvailable(verifiedPhone, null, "该手机号已被注册");

        String openid = StringUtils.isEmpty(dto.getOpenid()) ? null : dto.getOpenid().trim();
        if (StringUtils.isNotEmpty(openid)) {
            long count = distUserService.count(
                    new LambdaQueryWrapper<DistUser>().eq(DistUser::getOpenid, openid));
            if (count > 0) {
                throw new ServiceException("该微信已绑定其他账号");
            }
        }

        DistUserRoleType roleType = resolveRegistrationRole(dto, StringUtils.isNotEmpty(openid));
        DistStore selectedStore = roleType == DistUserRoleType.SALESMAN ? requireRegistrationStore(dto.getStoreId()) : null;
        Long resolvedReferrerId = resolveRegistrationReferrerId(dto);
        String realName = null;
        String idCardNo = null;
        if (roleType == DistUserRoleType.SALESMAN) {
            // 业务员后续会作为经营或合作协议的个人签署人；注册阶段先完成实名资料校验，避免合同生成时才发现资料缺失。
            realName = normalizeWechatRealName(dto.getRealName());
            idCardNo = normalizeWechatIdCardNo(dto.getIdCardNo());
            if (distUserService.count(new LambdaQueryWrapper<DistUser>()
                    .eq(DistUser::getIdCardNo, idCardNo)) > 0) {
                throw new ServiceException("该身份证已绑定其他账号");
            }
        }
        DistUser distUser = new DistUser();
        distUser.setOpenid(openid);
        distUser.setPhone(verifiedPhone);
        distUser.setPassword(encodeRequiredPassword(dto.getPassword()));
        distUser.setUsername(dto.getUsername() != null
                ? dto.getUsername()
                : ("用户" + verifiedPhone.substring(Math.max(0, verifiedPhone.length() - 4))));
        distUser.setRealName(realName);
        distUser.setIdCardNo(idCardNo);
        distUser.setAvatar(StringUtils.isEmpty(dto.getAvatar())
                ? null : appAvatarService.validateUploadedAvatarObjectKey(dto.getAvatar()));
        distUser.setRoleType(roleType);
        distUser.setLevel(resolveUserLevel(roleType));
        distUser.setStatus(false);
        if (roleType == DistUserRoleType.SALESMAN) {
            // 业务员只能申请加入已启用门店。门店同意前不计入正式员工，且 password 登录会被 pending 状态拦截。
            distUser.setStoreId(selectedStore.getId());
            distUser.setIsStoreEmployee(false);
            distUser.setJobStatus("pending");
        } else {
            distUser.setIsStoreEmployee(false);
        }
        applyIpLocation(distUser, request);

        applyRegistrationReferrer(distUser, resolvedReferrerId);

        saveWithRetry(distUser);
        if (roleType == DistUserRoleType.SALESMAN) {
            // 注册持久化成功后才注册事务后通知，保证待审核消息与真实申请一一对应。
            java.time.LocalDateTime appliedAt = distUser.getCreateTime() == null ? java.time.LocalDateTime.now()
                    : distUser.getCreateTime().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
            personnelApplicationNotificationService.notifyPendingApplication(distUser, false, appliedAt);
        }
        if (roleType == DistUserRoleType.OWNER && distUser.getReferrerId() != null) {
            // 注册携带 referrerId 与登录后扫码绑定执行同一归属规则，防止注册入口漏写业务员分佣归属。
            ownerSalesmanAttributionService.bindFromPromoter(distUser.getId(), distUser.getReferrerId());
        }
        if (roleType == DistUserRoleType.SALESMAN) {
            AppLoginVo pending = new AppLoginVo();
            pending.setNeedRegister(false);
            pending.setPendingApproval(true);
            pending.setDistUser(toSafeAppUser(distUser));
            return pending;
        }
        return buildLoginVo(distUser);
    }

    /** 将扫码/手输推广码解析为推荐人，并与旧版 referrerId 入参做一致性校验。 */
    private Long resolveRegistrationReferrerId(AppRegisterDTO dto) {
        return resolveRegistrationReferrerId(dto.getPromotionCode(), dto.getReferrerId());
    }

    private Long resolveRegistrationReferrerId(String rawCode, Long explicitId) {
        if (rawCode == null || rawCode.isBlank()) return explicitId;
        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9_-]{4,32}")) {
            throw new ServiceException("推荐码格式不正确");
        }
        DistUser referrer = distUserService.getByPromotionCode(code);
        if (referrer == null || referrer.getId() == null) {
            throw new ServiceException("推荐码不存在");
        }
        if (explicitId != null && !explicitId.equals(referrer.getId())) {
            throw new ServiceException("推荐码与推荐人不一致");
        }
        return referrer.getId();
    }

    /** 校验推荐人资格并只写入推荐关系，不改动车主/业务员组织树 parent_id。 */
    private void applyRegistrationReferrer(DistUser user, Long referrerId) {
        if (user == null || referrerId == null) return;
        DistUser referrer = distUserService.getById(referrerId);
        if (referrer == null || Boolean.TRUE.equals(referrer.getStatus())) {
            throw new ServiceException("推荐人不存在或已停用");
        }
        // 注册请求与已登录扫码绑定使用同一推广资格门禁，避免绕过推广资格规则。
        distributorEligibilityService.assertCanPromote(referrer);
        user.setReferrerId(referrerId);
    }

    /** IP 归属地仅用于注册初始地域；第三方查询异常不影响注册，区县因 IP 接口不提供而保留为空。 */
    private void applyIpLocation(DistUser user, HttpServletRequest request) {
        if (request == null) return;
        String ip = IpUtils.getIpAddr(request);
        if (StringUtils.isEmpty(ip) || IpUtils.isUnknown(ip) || IpUtils.internalIp(ip)) return;
        try {
            GaodeIpLocationVo location = gaodeMapService.ipLocation(ip);
            if (location != null) {
                user.setProvinceName(StringUtils.trim(location.getProvince()));
                user.setCityName(StringUtils.trim(location.getCity()));
            }
        } catch (Exception exception) {
            log.warn("注册 IP 定位失败，ip={}", ip, exception);
        }
    }

    /**
     * 普通手机号自助注册仅开放业务员申请；车主注册必须来自已有微信身份补资料流程。
     * appRole 和 role 仍作兼容读取，但组织身份字段不能授权创建门店或代理账号。
     */
    private DistUserRoleType resolveRegistrationRole(AppRegisterDTO dto, boolean hasWechatIdentity) {
        DistUserRoleType appRole = parseRegistrationRole(dto.getAppRole());
        DistUserRoleType role = parseRegistrationRole(dto.getRole());
        if (appRole != null && role != null && appRole != role) {
            throw new ServiceException("appRole 与 role 注册身份不一致");
        }
        DistUserRoleType requestedRole = appRole != null ? appRole : role;
        if (requestedRole == null) {
            if (!hasWechatIdentity) {
                throw new ServiceException("普通手机号注册仅支持申请成为业务员");
            }
            return DistUserRoleType.OWNER;
        }
        if (requestedRole == DistUserRoleType.OWNER && !hasWechatIdentity) {
            throw new ServiceException("车主请通过微信登录完成注册");
        }
        return requestedRole;
    }

    private DistUserRoleType parseRegistrationRole(String value) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        return switch (value.trim().toLowerCase()) {
            case "car_owner", "owner" -> DistUserRoleType.OWNER;
            // 普通注册是否允许车主由微信身份校验；组织身份必须由后台创建，不能由客户端声明。
            case "salesman" -> DistUserRoleType.SALESMAN;
            case "store_manager", "store", "district_agent", "city_agent", "province_agent" ->
                    throw new ServiceException("公开注册不支持创建组织身份，请联系管理员开通账号");
            default -> throw new ServiceException("不支持的注册身份");
        };
    }

    /** 业务员必须选择状态正常的真实门店，不能仅信任客户端传入的门店编号。 */
    private DistStore requireRegistrationStore(Long storeId) {
        if (storeId == null) {
            throw new ServiceException("请选择申请加入的门店");
        }
        DistStore store = distStoreService.getById(storeId);
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所选门店不存在或已停用");
        }
        return store;
    }

    private DistUserLevel resolveUserLevel(DistUserRoleType roleType) {
        return switch (roleType) {
            case OWNER -> DistUserLevel.OWNER;
            case SALESMAN -> DistUserLevel.SALESMAN;
            case STORE -> DistUserLevel.STORE;
            case DISTRICT_AGENT -> DistUserLevel.DISTRICT_AGENT;
            case CITY_AGENT -> DistUserLevel.CITY_AGENT;
            case PROVINCE_AGENT -> DistUserLevel.PROVINCE_AGENT;
            case ADMIN -> DistUserLevel.ADMIN;
        };
    }

    @Override
    public void sendRegisterSmsCode(String phoneNumber) {
        sendSmsCode(SCENE_REGISTER, phoneNumber);
    }

    @Override
    public void sendPasswordResetSmsCode(String phoneNumber) {
        String phone = normalizeRequiredPhone(phoneNumber);
        // 不存在可重置账号时保持与正常请求一致的成功响应，避免公开接口被用于枚举手机号。
        boolean hasResettableAccount = distUserService.count(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getPhone, phone)
                .in(DistUser::getRoleType, PASSWORD_LOGIN_ROLE_TYPES)) > 0;
        if (!hasResettableAccount) {
            redisCache.setCacheObjectIfAbsent(buildLockKey(SCENE_PASSWORD_RESET, phone),
                    UUID.randomUUID().toString(), safeResendIntervalSeconds(), TimeUnit.SECONDS);
            return;
        }
        sendPasswordResetSmsVerification(phone);
    }

    @Override
    public boolean handlePasswordResetSmsReceipt(String verificationId, boolean delivered) {
        if (StringUtils.isEmpty(verificationId) || !verificationId.matches("[a-fA-F0-9]{32}")) {
            return false;
        }
        boolean updated = redisCache.markSmsVerificationDelivery(buildPasswordResetStateKey(verificationId),
            buildPasswordResetCodeKey(verificationId), delivered);
        log.info("SMS_RECEIPT_EVENT={} scene={}, verificationId={}, applied={}",
            delivered ? "DELIVERED" : "DELIVERY_FAILED", SCENE_PASSWORD_RESET, verificationId, updated);
        return updated;
    }

    @Override
    public AppPasswordResetChallengeVO verifyPasswordResetSmsCode(AppPasswordResetVerifyDTO dto) {
        if (dto == null) throw new ServiceException("短信验证失败，请重新获取验证码");
        String phone = normalizeRequiredPhone(dto.getPhone());
        try {
            verifyPasswordResetSmsVerification(phone, dto.getSmsCode());
        } catch (ServiceException exception) {
            throw new ServiceException("短信验证失败，请重新获取验证码");
        }

        List<DistUser> users = distUserService.list(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getPhone, phone)
                .in(DistUser::getRoleType, PASSWORD_LOGIN_ROLE_TYPES));
        if (users == null || users.isEmpty()) {
            throw new ServiceException("短信验证失败，请重新获取验证码");
        }

        String token = UUID.randomUUID().toString().replace("-", "");
        PasswordResetChallenge challenge = new PasswordResetChallenge(phone,
                users.stream().map(DistUser::getId).toList());
        redisCache.setCacheObject(PASSWORD_RESET_CHALLENGE_PREFIX + token, challenge, 5, TimeUnit.MINUTES);

        AppPasswordResetChallengeVO result = new AppPasswordResetChallengeVO();
        result.setResetToken(token);
        result.setAccountOptions(users.stream().map(this::toPasswordResetOption).toList());
        return result;
    }

    private AppLoginAccountOptionVO toPasswordResetOption(DistUser user) {
        AppLoginAccountOptionVO option = new AppLoginAccountOptionVO();
        option.setUserId(user.getId());
        option.setRoleType(user.getRoleType().getCode());
        option.setRoleName(loginRoleName(user.getRoleType()));
        option.setDisplayName(option.getRoleName() + "账号");
        option.setPhone(maskPhone(user.getPhone()));
        if (user.getStoreId() != null && user.getRoleType() == DistUserRoleType.STORE) {
            DistStore store = distStoreService.getById(user.getStoreId());
            if (store != null) option.setStoreName(store.getStoreName());
        }
        if (isAgent(user)) option.setRegionName(resolveAgentRegion(user));
        return option;
    }

    @Override
    public void resetPassword(AppPasswordResetDTO dto) {
        if (dto == null || !StringUtils.hasText(dto.getResetToken()) || dto.getUserId() == null) {
            throw new ServiceException("重置凭证已失效，请重新验证手机号");
        }
        if (!StringUtils.equals(dto.getNewPassword(), dto.getConfirmPassword())) {
            throw new ServiceException("两次输入的密码不一致");
        }
        String password = normalizeRequiredText(dto.getNewPassword(), "新密码不能为空");
        if (password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH) {
            throw new ServiceException("新密码长度必须在6到20位之间");
        }

        String token = dto.getResetToken().trim();
        String key = PASSWORD_RESET_CHALLENGE_PREFIX + token;
        String lockKey = PASSWORD_RESET_LOCK_PREFIX + token;
        String lockValue = UUID.randomUUID().toString();
        if (!redisCache.setCacheObjectIfAbsent(lockKey, lockValue, 30, TimeUnit.SECONDS)) {
            throw new ServiceException("重置请求正在处理中，请稍后重试");
        }
        try {
            PasswordResetChallenge challenge = redisCache.getCacheObject(key);
            if (challenge == null || !challenge.userIds().contains(dto.getUserId())) {
                throw new ServiceException("重置凭证已失效，请重新验证手机号");
            }
            // Update only the selected row and guard it with the verified phone to preserve account isolation.
            UpdateWrapper<DistUser> update = new UpdateWrapper<DistUser>()
                    .eq("id", dto.getUserId())
                    .eq("phone", challenge.phone())
                    .set("password", SecurityUtils.encryptPassword(password));
            if (!distUserService.update(update)) {
                throw new ServiceException("账号信息已变化，请重新验证手机号");
            }
            redisCache.deleteObject(key);
        } finally {
            redisCache.deleteObjectIfValueMatches(lockKey, lockValue);
        }
    }

    static record PasswordResetChallenge(String phone, List<Long> userIds) implements java.io.Serializable {}

    @Override
    public void sendWechatMobileBindSmsCode(String phoneNumber) {
        sendSmsCode(SCENE_WECHAT_MOBILE_BIND, phoneNumber);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppLoginVo completeWechatMobileBind(AppWechatMobileCompleteDTO dto) {
        if (dto == null) throw new ServiceException("绑定参数不能为空");
        MobileWechatIdentity identity = getOneTimeIdentity(MOBILE_PENDING_AUTH_PREFIX, dto.getPendingAuthToken(), "微信登录状态已过期，请重新登录");
        String phoneRegion = AppPhoneRegionSupport.parseRegion(dto.getPhoneRegion());
        String phone;
        if (AppPhoneRegionSupport.isMainland(phoneRegion)) {
            phone = normalizeRequiredPhone(dto.getPhone());
            verifySmsCode(SCENE_WECHAT_MOBILE_BIND, phone, dto.getSmsCode());
        } else {
            // 港澳台号码无法通过国内短信通道验证归属：跳过验证码仅做格式校验，注册后实名资料进入人工审核。
            phone = AppPhoneRegionSupport.normalizePhone(phoneRegion, dto.getPhone());
        }

        // 同一手机号可以同时存在车主入口与组织账号。这里必须沿用小程序微信入口的
        // 车主筛选规则，不能用 getOne 随机取到业务员/门店/代理记录。
        DistUser existing = findWechatOwnerByPhone(phone);
        if (existing != null) {
            // 港澳台号码跳过了短信验证，无法证明号码归属；命中已有账号时必须转人工处理，防止冒绑。
            if (!AppPhoneRegionSupport.isMainland(phoneRegion)) {
                throw new ServiceException("该手机号已注册，港澳台用户如需绑定微信请联系客服处理");
            }
            ensureWechatLoginAllowed(existing);
            ensureWechatOwner(existing);
            ensureMobileWechatIdentityAvailable(identity.getOpenid(), existing.getId());
            existing.setWechatAppOpenid(identity.getOpenid());
            existing.setWechatUnionid(identity.getUnionid());
            if (!distUserService.updateById(existing)) throw new ServiceException("微信绑定失败，请重试");
            redisCache.deleteObject(MOBILE_PENDING_AUTH_PREFIX + dto.getPendingAuthToken().trim());
            return buildLoginVo(existing, DistUserRoleType.OWNER.getCode());
        }

        // 手机号已被纯组织账号占用时，不允许错误地创建第二个车主账号；
        // 与小程序微信入口保持一致，需由后台先为该账号保留车主微信入口。
        if (distUserService.count(new LambdaQueryWrapper<DistUser>().eq(DistUser::getPhone, phone)) > 0) {
            throw new ServiceException("该手机号未配置车主微信入口，请使用组织账号密码登录或联系管理员开通车主入口");
        }
        String registrationToken = UUID.randomUUID().toString().replace("-", "");
        redisCache.setCacheObject(MOBILE_REGISTRATION_PREFIX + registrationToken,
                new MobileWechatRegistration(phone, phoneRegion, identity.getOpenid(), identity.getUnionid(), identity.getWechatNickname(),
                        identity.getWechatAvatarUrl(), identity.isProfileAuthorized()), 10, TimeUnit.MINUTES);
        redisCache.deleteObject(MOBILE_PENDING_AUTH_PREFIX + dto.getPendingAuthToken().trim());
        AppLoginVo vo = new AppLoginVo();
        vo.setNeedRegister(true);
        vo.setRegistrationToken(registrationToken);
        return vo;
    }

    /**
     * 手机号密码登录面向组织账号；微信登录面向车主入口。若同手机号下两类账号并存，
     * 移动微信身份只绑定至 role=OWNER 或保留 ownerWechatEnabled 的那条记录。
     */
    private DistUser findWechatOwnerByPhone(String phone) {
        List<DistUser> users = distUserService.list(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getPhone, phone));
        List<DistUser> ownerEntries = users.stream()
                .filter(user -> user.getRoleType() == DistUserRoleType.OWNER
                        || Boolean.TRUE.equals(user.getOwnerWechatEnabled()))
                .toList();
        if (ownerEntries.isEmpty()) {
            return null;
        }
        if (ownerEntries.size() > 1) {
            throw new ServiceException("该手机号对应多个车主微信入口，请联系管理员处理");
        }
        return ownerEntries.get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppLoginVo registerWechatMobile(AppWechatMobileRegisterDTO dto, HttpServletRequest request) {
        if (dto == null) throw new ServiceException("注册参数不能为空");
        MobileWechatRegistration registration = getOneTimeRegistration(dto.getRegistrationToken());
        IdCardType idCardType = IdCardType.normalize(dto.getIdCardType());
        boolean mainlandPhone = AppPhoneRegionSupport.isMainland(registration.getPhoneRegion());
        if (!mainlandPhone && idCardType == IdCardType.MAINLAND_ID) {
            throw new ServiceException("手机号区号与证件类型不匹配");
        }
        ensurePhoneAvailable(registration.getPhone(), null, "该手机号已被注册，请重新使用微信登录并完成绑定");
        ensureMobileWechatIdentityAvailable(registration.getOpenid(), null);
        String realName = normalizeWechatRealName(dto.getRealName());
        String encodedPassword = idCardType == IdCardType.MAINLAND_ID
                ? encodeRequiredPassword(dto.getPassword())
                // 港澳台证件走微信登录，密码可选；填写时仍按统一规则校验强度。
                : (StringUtils.isBlank(dto.getPassword()) ? null : encodeRequiredPassword(dto.getPassword()));
        String idCardNo = idCardType.validateCardNo(dto.getIdCardNo());
        String idCardImages = idCardType == IdCardType.MAINLAND_ID
                ? null
                : normalizeWechatIdCardImages(dto.getIdCardImages());
        if (idCardType != IdCardType.MAINLAND_ID) {
            String prefix = "registration-id/" + dto.getRegistrationToken().trim() + "/";
            for (String key : idCardImages.split(",")) {
                if (!key.startsWith(prefix)) throw new ServiceException("证件照片不属于本次注册");
                if (!objectStorageService.exists(storageProperties.getPrivateBucket(), key)) {
                    throw new ServiceException("证件照片不存在，请重新上传");
                }
            }
        }
        Long resolvedReferrerId = resolveRegistrationReferrerId(dto.getPromotionCode(), null);
        if (distUserService.count(new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getIdCardNo, idCardNo)) > 0) {
            throw new ServiceException("该证件号已绑定其他账号");
        }
        DistUser user = new DistUser();
        user.setPhone(registration.getPhone());
        user.setPhoneRegion(registration.getPhoneRegion());
        user.setWechatAppOpenid(registration.getOpenid());
        user.setWechatUnionid(registration.getUnionid());
        user.setPassword(encodedPassword);
        user.setUsername(resolveWechatUsername(registration.getWechatNickname(), registration.getPhone()));
        user.setRealName(realName);
        user.setIdCardNo(idCardNo);
        user.setIdCardType(idCardType.getCode());
        user.setAuditStatus(idCardType == IdCardType.MAINLAND_ID
                ? RegistrationAuditStatus.AUTO_VERIFIED.getCode()
                : RegistrationAuditStatus.PENDING.getCode());
        user.setIdCardImages(idCardImages);
        user.setRoleType(DistUserRoleType.OWNER);
        user.setLevel(DistUserLevel.OWNER);
        user.setStatus(false);
        user.setIsStoreEmployee(false);
        applyIpLocation(user, request);
        applyRegistrationReferrer(user, resolvedReferrerId);
        saveWithRetry(user);
        if (user.getReferrerId() != null) {
            // 微信新用户同样沿用车主推荐归属规则；这里只在注册成功后建立业务员归属。
            ownerSalesmanAttributionService.bindFromPromoter(user.getId(), user.getReferrerId());
        }
        uploadWechatAvatarBestEffort(user, registration.getWechatAvatarUrl());
        redisCache.deleteObject(MOBILE_REGISTRATION_PREFIX + dto.getRegistrationToken().trim());
        if (idCardType != IdCardType.MAINLAND_ID) {
            // 港澳台实名进入人工审核：不签发 token；审核通过后用户重新微信登录即可进入。
            AppLoginVo vo = new AppLoginVo();
            vo.setPendingApproval(true);
            return vo;
        }
        return buildLoginVo(user, DistUserRoleType.OWNER.getCode());
    }

    @Override
    public ObjectStorageUploadVo uploadWechatRegistrationIdCard(String registrationToken, MultipartFile file) {
        MobileWechatRegistration registration = getOneTimeRegistration(registrationToken);
        // +86 手机号的港澳台证件持有人也需人工审核，上传资格由短时注册凭证限定。
        if (file == null || file.isEmpty() || file.getSize() > 5L * 1024 * 1024
                || file.getContentType() == null || !List.of("image/jpeg", "image/png", "image/webp").contains(file.getContentType())) {
            throw new ServiceException("证件照仅支持5MB以内的JPG、PNG或WEBP图片");
        }
        return objectStorageService.upload(file, "registration-id/" + registrationToken.trim(), ObjectStorageAccessPolicy.PRIVATE);
    }

    /**
     * 港澳台证件照：1-2 张 objectKey，逗号串存储；后台审核时按需签名预览。
     */
    private String normalizeWechatIdCardImages(List<String> images) {
        if (images == null || images.isEmpty()) {
            throw new ServiceException("请上传证件照片");
        }
        if (images.size() > 2) {
            throw new ServiceException("证件照片最多上传2张");
        }
        List<String> normalized = new ArrayList<>();
        for (String item : images) {
            String value = item == null ? "" : item.trim();
            if (StringUtils.isNotEmpty(value)) {
                normalized.add(value);
            }
        }
        if (normalized.isEmpty()) {
            throw new ServiceException("请上传证件照片");
        }
        String joined = String.join(",", normalized);
        if (joined.length() > 1000) {
            throw new ServiceException("证件照片信息过长");
        }
        return joined;
    }

    private String normalizeWechatRealName(String value) {
        String normalized = normalizeRequiredText(value, "真实姓名不能为空");
        if (!normalized.matches("^[\\p{L}\\p{M}·•\\s]{2,30}$")) {
            throw new ServiceException("真实姓名格式不正确");
        }
        return normalized.replaceAll("\\s+", " ");
    }

    private String normalizeWechatIdCardNo(String value) {
        String normalized = normalizeRequiredText(value, "身份证号不能为空").toUpperCase(Locale.ROOT);
        if (!com.ruoyi.server.utils.AppIdentityProfileSupport.isValidIdCardNo(normalized)) {
            throw new ServiceException("身份证号格式不正确");
        }
        return normalized;
    }

    private String resolveWechatUsername(String nickname, String phone) {
        String value = StringUtils.trimToEmpty(nickname).replaceAll("[\\p{Cc}]", "");
        if (value.length() > 64) {
            value = value.substring(0, 64);
        }
        if (StringUtils.isEmpty(value)) {
            String suffix = phone == null || phone.length() < 4 ? "****" : phone.substring(phone.length() - 4);
            return "微信用户" + suffix;
        }
        return value;
    }

    /**
     * 微信临时头像只在账号创建成功后下载并上传。任何网络、域名、MIME 或对象存储失败都只降级为默认头像，
     * 不回滚已经完成的实名注册，也不把微信临时 URL 写入业务表。
     */
    private void uploadWechatAvatarBestEffort(DistUser user, String avatarUrl) {
        if (objectStorageService == null || StringUtils.isEmpty(avatarUrl) || user == null || user.getId() == null) {
            return;
        }
        try {
            URI uri = URI.create(avatarUrl.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || !("qlogo.cn".equals(host) || host.endsWith(".qlogo.cn"))) {
                throw new IllegalArgumentException("头像地址不是受信任的微信 HTTPS 域名");
            }
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("Accept", "image/jpeg,image/png,image/webp")
                    .GET().build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalArgumentException("头像响应不可用或超过大小限制");
            }
            long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
            if (contentLength > MAX_WECHAT_AVATAR_BYTES) {
                throw new IllegalArgumentException("头像响应不可用或超过大小限制");
            }
            byte[] content = readLimited(response.body(), MAX_WECHAT_AVATAR_BYTES);
            if (content.length == 0) {
                throw new IllegalArgumentException("头像响应不可用或超过大小限制");
            }
            String contentType = detectImageContentType(content);
            if (contentType == null) {
                throw new IllegalArgumentException("头像文件类型不受支持");
            }
            String extension = "image/png".equals(contentType) ? "png" : ("image/webp".equals(contentType) ? "webp" : "jpg");
            String objectKey = "avatar/wechat/" + user.getId() + "/" + UUID.randomUUID() + "." + extension;
            objectStorageService.putBytes(content, objectKey, contentType, ObjectStorageAccessPolicy.PUBLIC);
            DistUser patch = new DistUser();
            patch.setId(user.getId());
            patch.setAvatar(objectKey);
            if (distUserService.updateById(patch)) {
                user.setAvatar(objectKey);
            }
        } catch (Exception exception) {
            log.warn("微信头像同步失败，账号继续使用默认头像，userId={}, reason={}", user.getId(), exception.getMessage());
        }
    }

    /** 以流方式读取头像，避免仅在下载完成后才检查大小导致内存被异常响应耗尽。 */
    private byte[] readLimited(InputStream input, int maxBytes) throws java.io.IOException {
        try (InputStream source = input; ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(maxBytes, 64 * 1024))) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = source.read(buffer)) != -1) {
                if (total > maxBytes - read) {
                    throw new IllegalArgumentException("头像响应不可用或超过大小限制");
                }
                output.write(buffer, 0, read);
                total += read;
            }
            return output.toByteArray();
        }
    }

    private String detectImageContentType(byte[] content) {
        if (content.length >= 3 && (content[0] & 0xff) == 0xff && (content[1] & 0xff) == 0xd8 && (content[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (content.length >= 8 && (content[0] & 0xff) == 0x89 && content[1] == 0x50 && content[2] == 0x4e
                && content[3] == 0x47 && content[4] == 0x0d && content[5] == 0x0a && content[6] == 0x1a && content[7] == 0x0a) {
            return "image/png";
        }
        if (content.length >= 12 && content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F'
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private MobileWechatIdentity getOneTimeIdentity(String prefix, String token, String expiredMessage) {
        String normalizedToken = normalizeRequiredText(token, "微信登录凭证不能为空");
        MobileWechatIdentity identity = redisCache.getCacheObject(prefix + normalizedToken);
        if (identity == null || StringUtils.isEmpty(identity.getOpenid())) throw new ServiceException(expiredMessage);
        return identity;
    }

    private MobileWechatRegistration getOneTimeRegistration(String token) {
        String normalizedToken = normalizeRequiredText(token, "注册凭证不能为空");
        MobileWechatRegistration registration = redisCache.getCacheObject(MOBILE_REGISTRATION_PREFIX + normalizedToken);
        if (registration == null || StringUtils.isEmpty(registration.getOpenid())) {
            throw new ServiceException("注册凭证已过期，请重新使用微信登录");
        }
        return registration;
    }

    private void ensureMobileWechatIdentityAvailable(String openid, Long excludeUserId) {
        LambdaQueryWrapper<DistUser> query = new LambdaQueryWrapper<DistUser>().eq(DistUser::getWechatAppOpenid, openid);
        if (excludeUserId != null) query.ne(DistUser::getId, excludeUserId);
        if (distUserService.count(query) > 0) throw new ServiceException("该微信已绑定其他账号");
    }

    @lombok.Data
    @lombok.AllArgsConstructor
    private static class MobileWechatIdentity implements java.io.Serializable {
        private String openid;
        private String unionid;
        private String wechatNickname;
        private String wechatAvatarUrl;
        private boolean profileAuthorized;
    }

    @lombok.Data
    @lombok.AllArgsConstructor
    private static class MobileWechatRegistration implements java.io.Serializable {
        private String phone;
        private String phoneRegion;
        private String openid;
        private String unionid;
        private String wechatNickname;
        private String wechatAvatarUrl;
        private boolean profileAuthorized;
    }

    @Override
    public void sendUpdatePhoneSmsCode(String phoneNumber) {
        sendSmsCode(SCENE_UPDATE_PHONE, phoneNumber);
    }

    @Override
    public void sendSensitiveOperationSmsCode(String phoneNumber) {
        // 当前短信供应商共用敏感操作模板；绑卡等操作沿用换绑手机号场景，避免新增无配置模板。
        sendSmsCode(SCENE_UPDATE_PHONE, phoneNumber);
    }

    @Override
    public void verifySensitiveOperationSmsCode(String phoneNumber, String smsCode) {
        verifySmsCode(SCENE_UPDATE_PHONE, phoneNumber, smsCode);
    }

    /**
     * 按业务场景发送验证码短信。普通阿里云 SMS 只负责投递模板短信，因此验证码由服务端生成，
     * 并在短信发送成功后按手机号和业务场景保存到 Redis，供后续本地校验和一次性消费。
     */
    private void sendSmsCode(String sceneCode, String phoneNumber) {
        ensureSmsEnabled();
        String normalizedSceneCode = normalizeSceneCode(sceneCode);
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);

        String lockKey = buildLockKey(normalizedSceneCode, normalizedPhone);
        String lockToken = UUID.randomUUID().toString();
        if (!redisCache.setCacheObjectIfAbsent(lockKey, lockToken, safeResendIntervalSeconds(), TimeUnit.SECONDS)) {
            throw new ServiceException("短信发送过于频繁，请稍后再试");
        }

        try {
            String verifyCode = isTestMode() ? resolveTestCode() : generateSmsCode();
            if (!isTestMode()) {
                aliyunSmsService.sendSceneSms(
                    normalizedSceneCode,
                    normalizedPhone,
                    Map.of(resolveTemplateParamName(), verifyCode),
                    null
                );
            }
            redisCache.setCacheObjectAndDeleteCounter(
                buildCodeKey(normalizedSceneCode, normalizedPhone),
                verifyCode,
                safeTtlSeconds(),
                TimeUnit.SECONDS,
                buildFailedAttemptsKey(normalizedSceneCode, normalizedPhone)
            );
        } catch (RuntimeException exception) {
            // 短信平台调用失败时仅释放本请求持有的占位，不能误删过期后被新请求占用的锁。
            redisCache.deleteObjectIfValueMatches(lockKey, lockToken);
            throw exception;
        }
    }

    /**
     * 普通 SendSms 不提供云端验证码核验。验证码先以 PENDING 状态写入 Redis，再在短信服务
     * 返回 OK 后原子激活，避免"短信已收到但后端没有可校验验证码"的迁移断层。
     */
    private void sendPasswordResetSmsVerification(String phone) {
        ensureSmsEnabled();
        String indexKey = buildPasswordResetIndexKey(phone);
        String lockKey = buildLockKey(SCENE_PASSWORD_RESET, phone);
        String lockToken = UUID.randomUUID().toString();
        if (!redisCache.setCacheObjectIfAbsent(lockKey, lockToken, safeResendIntervalSeconds(), TimeUnit.SECONDS)) {
            throw new ServiceException("短信发送过于频繁，请稍后再试");
        }
        String verificationId = UUID.randomUUID().toString().replace("-", "");
        String code = isTestMode() ? resolveTestCode() : generateSmsCode();
        String codeKey = buildPasswordResetCodeKey(verificationId);
        String stateKey = buildPasswordResetStateKey(verificationId);
        try {
            if (!redisCache.createPendingSmsVerification(indexKey, verificationId, codeKey, code, stateKey,
                    safeTtlSeconds())) {
                throw new ServiceException("短信发送过于频繁，请稍后再试");
            }
            AliyunSmsSendResult result = isTestMode() ? null : aliyunSmsService.sendSceneSms(
                SCENE_PASSWORD_RESET, phone, Map.of(resolveTemplateParamName(), code), verificationId);
            if (!redisCache.activateSmsVerification(indexKey, verificationId, stateKey)) {
                // 短暂 Redis 波动后仍可由后续同一请求重试；短信已被阿里云受理时不误报投递失败。
                log.warn("SMS_VERIFY_EVENT=ACTIVATION_DEFERRED scene={}, verificationId={}, phone={}, providerRequestId={}, bizId={}",
                    SCENE_PASSWORD_RESET, verificationId, maskPhone(phone),
                    result == null ? null : result.getRequestId(), result == null ? null : result.getBizId());
            } else {
                log.info("SMS_VERIFY_EVENT=ACTIVE scene={}, verificationId={}, phone={}, providerRequestId={}, bizId={}",
                    SCENE_PASSWORD_RESET, verificationId, maskPhone(phone),
                    result == null ? null : result.getRequestId(), result == null ? null : result.getBizId());
            }
        } catch (RuntimeException exception) {
            redisCache.deleteObjectIfValueMatches(lockKey, lockToken);
            log.warn("SMS_VERIFY_EVENT=SEND_REJECTED scene={}, phone={}, reason={}",
                SCENE_PASSWORD_RESET, maskPhone(phone), exception.getMessage());
            throw exception;
        }
    }

    private void verifyPasswordResetSmsVerification(String phone, String smsCode) {
        if (StringUtils.isEmpty(smsCode)) {
            throw new ServiceException("短信验证码不能为空");
        }
        String verificationId = redisCache.getSmsVerificationIndex(buildPasswordResetIndexKey(phone));
        if (StringUtils.isEmpty(verificationId)) {
            log.warn("SMS_VERIFY_EVENT=MISSING scene={}, phone={}", SCENE_PASSWORD_RESET, maskPhone(phone));
            throw new ServiceException("短信验证码已过期，请重新获取");
        }
        long result = redisCache.verifyAndConsumeSmsVerification(buildPasswordResetIndexKey(phone), verificationId,
            buildPasswordResetCodeKey(verificationId), buildPasswordResetStateKey(verificationId),
            buildPasswordResetAttemptsKey(verificationId), smsCode.trim(), SMS_CODE_MAX_FAILED_ATTEMPTS,
            safeTtlSeconds());
        if (result != 1L) {
            String reason = switch ((int) result) {
                case -1 -> "MISMATCH";
                case 2 -> "MAX_ATTEMPTS";
                case 3 -> "PENDING";
                case 4 -> "DELIVERY_FAILED";
                default -> "MISSING";
            };
            log.warn("SMS_VERIFY_EVENT={} scene={}, verificationId={}, phone={}", reason,
                SCENE_PASSWORD_RESET, verificationId, maskPhone(phone));
            throw new ServiceException("短信验证失败，请重新获取验证码");
        }
        log.info("SMS_VERIFY_EVENT=CONSUMED scene={}, verificationId={}, phone={}",
            SCENE_PASSWORD_RESET, verificationId, maskPhone(phone));
    }

    /**
     * 通过阿里云号码认证 accessToken 取号。
     */
    @Override
    public String resolvePhoneByAccessToken(String accessToken) {
        String resolvedPhone = normalizeOptionalPhone(aliyunPhoneAuthService.getMobileByToken(accessToken));
        if (StringUtils.isEmpty(resolvedPhone)) {
            throw new ServiceException("号码认证未返回有效手机号");
        }
        return resolvedPhone;
    }

    @Override
    public void updatePhone(Long distUserId, AppUserPhoneUpdateDTO dto) {
        if (distUserId == null) {
            throw new ServiceException("用户不存在");
        }
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            throw new ServiceException("用户不存在");
        }
        // 港澳台实名账号的手机号与人工审核绑定，暂不支持在线换绑，需人工核验后由后台修改。
        if (!AppPhoneRegionSupport.isMainland(AppPhoneRegionSupport.parseRegion(user.getPhoneRegion()))) {
            throw new ServiceException("港澳台实名用户暂不支持在线更换手机号，请联系客服");
        }
        String phone = resolveVerifiedPhone(
                SCENE_UPDATE_PHONE,
                dto.getPhone(),
                dto.getSmsCode(),
                dto.getPhoneAuthAccessToken()
        );
        ensurePhoneAvailable(phone, distUserId, "该手机号已被其他用户绑定");
        // 只更新手机号，并确认读取时的原手机号尚未变化，避免覆盖资料维护等并发写入。
        UpdateWrapper<DistUser> update = new UpdateWrapper<DistUser>()
                .eq("id", distUserId)
                .set("phone", phone);
        if (user.getPhone() == null) {
            update.isNull("phone");
        } else {
            update.eq("phone", user.getPhone());
        }
        if (!distUserService.update(update)) {
            throw new ServiceException("手机号已被其他操作更新，请刷新后重试");
        }
    }

    /**
     * 本地校验并一次性消费短信验证码。连续输错达到上限时由 Redis 原子作废验证码，
     * 避免普通短信发送接口切换后仍依赖阿里云短信认证产品的云端核验能力。
     */
    private void verifySmsCode(String sceneCode, String phoneNumber, String smsCode) {
        ensureSmsEnabled();
        String normalizedSceneCode = normalizeSceneCode(sceneCode);
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);
        if (StringUtils.isEmpty(smsCode)) {
            throw new ServiceException("短信验证码不能为空");
        }

        long verificationResult = redisCache.verifyAndConsumeCacheObject(
            buildCodeKey(normalizedSceneCode, normalizedPhone),
            buildFailedAttemptsKey(normalizedSceneCode, normalizedPhone),
            smsCode.trim(),
            SMS_CODE_MAX_FAILED_ATTEMPTS,
            safeTtlSeconds(),
            TimeUnit.SECONDS
        );
        if (verificationResult == -1L) {
            throw new ServiceException("短信验证码不正确");
        }
        if (verificationResult == 2L) {
            throw new ServiceException("短信验证码错误次数过多，请重新获取");
        }
        if (verificationResult != 1L) {
            throw new ServiceException("短信验证码已过期，请重新获取");
        }
    }

    /**
     * 优先使用号码认证取号；没有 accessToken 时使用本地校验的 SMS 验证码。
     */
    private String resolveVerifiedPhone(String sceneCode, String phoneNumber, String smsCode, String phoneAuthAccessToken) {
        if (StringUtils.isNotEmpty(phoneAuthAccessToken)) {
            String resolvedPhone = resolvePhoneByAccessToken(phoneAuthAccessToken);
            String normalizedInputPhone = normalizeOptionalPhone(phoneNumber);
            if (StringUtils.isNotEmpty(normalizedInputPhone) && !StringUtils.equals(normalizedInputPhone, resolvedPhone)) {
                throw new ServiceException("号码认证返回的手机号与提交手机号不一致");
            }
            return resolvedPhone;
        }
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);
        if (StringUtils.isEmpty(smsCode)) {
            throw new ServiceException("请先完成短信验证码校验或号码认证");
        }
        verifySmsCode(sceneCode, normalizedPhone, smsCode);
        return normalizedPhone;
    }

    /**
     * 检查手机号唯一性。换绑场景允许排除当前用户自己，避免把原号码误判成冲突。
     */
    private void ensurePhoneAvailable(String phoneNumber, Long excludeUserId, String occupiedMessage) {
        // 调用方已完成短信/号码认证或按区号规范化；这里仅按存储值查重，不能再次套用内地号码规则。
        LambdaQueryWrapper<DistUser> queryWrapper = new LambdaQueryWrapper<DistUser>()
                .eq(DistUser::getPhone, phoneNumber);
        if (excludeUserId != null) {
            queryWrapper.ne(DistUser::getId, excludeUserId);
        }
        if (distUserService.count(queryWrapper) > 0) {
            throw new ServiceException(StringUtils.isEmpty(occupiedMessage) ? "该手机号已被占用" : occupiedMessage);
        }
    }

    /**
     * 推广码对外可见且要求唯一，因此在并发冲突时做有限次重试。
     */
    private void saveWithRetry(DistUser distUser) {
        if (distUser.getRoleType() == DistUserRoleType.OWNER) {
            // 车主在支付5000元购车定金前不生成自己的推广码。
            distUser.setPromotionCode(null);
            try {
                if (distUserService.save(distUser)) return;
            } catch (DuplicateKeyException duplicate) {
                throw new ServiceException("手机号或微信账号已被注册");
            }
            throw new ServiceException("注册失败");
        }
        boolean saved = false;
        for (int i = 0; i < 3; i++) {
            distUser.setPromotionCode(promotionCodeService.generateAvailableCode());
            try {
                saved = distUserService.save(distUser);
                if (saved) {
                    return;
                }
            } catch (DuplicateKeyException e) {
                // 数据库唯一键还覆盖手机号、openid 等字段，只有推广码确实被占用时才允许重试。
                if (!distUserService.countByPromotionCode(distUser.getPromotionCode())) {
                    throw new ServiceException("手机号或微信账号已被注册");
                }
                log.warn("推广码冲突，第{}次重试", i + 1);
                if (i == 2) {
                    throw new ServiceException("注册失败，请重试");
                }
            }
        }
        if (!saved) {
            throw new ServiceException("注册失败");
        }
    }

    private void ensureSmsEnabled() {
        if (!Boolean.TRUE.equals(smsCodeProperties.getEnabled()) && !isTestMode()) {
            throw new ServiceException("短信验证码功能未开启");
        }
    }

    private boolean isTestMode() {
        return Boolean.TRUE.equals(smsCodeProperties.getTestModeEnabled());
    }

    private String resolveTestCode() {
        return StringUtils.isEmpty(smsCodeProperties.getTestCode()) ? "123456" : smsCodeProperties.getTestCode().trim();
    }

    private String normalizeSceneCode(String sceneCode) {
        if (StringUtils.isEmpty(sceneCode)) {
            throw new ServiceException("验证码场景不能为空");
        }
        return sceneCode.trim();
    }

    private String normalizeRequiredPhone(String phoneNumber) {
        String normalizedPhone = normalizeOptionalPhone(phoneNumber);
        if (StringUtils.isEmpty(normalizedPhone)) {
            throw new ServiceException("手机号不能为空");
        }
        return normalizedPhone;
    }

    /**
     * 在入口处统一校验手机号格式，后续逻辑默认这里拿到的是合法手机号。
     */
    private String normalizeOptionalPhone(String phoneNumber) {
        if (StringUtils.isEmpty(phoneNumber)) {
            return null;
        }
        String normalizedPhone = phoneNumber.trim();
        if (!PHONE_PATTERN.matcher(normalizedPhone).matches()) {
            throw new ServiceException("手机号格式不正确");
        }
        return normalizedPhone;
    }

    private int safeCodeLength() {
        return smsCodeProperties.getCodeLength() == null || smsCodeProperties.getCodeLength() < 4 ? 6 : smsCodeProperties.getCodeLength();
    }

    private String generateSmsCode() {
        int codeLength = safeCodeLength();
        StringBuilder code = new StringBuilder(codeLength);
        for (int i = 0; i < codeLength; i++) {
            code.append(SMS_CODE_RANDOM.nextInt(10));
        }
        return code.toString();
    }

    private int safeTtlSeconds() {
        return smsCodeProperties.getTtlSeconds() == null || smsCodeProperties.getTtlSeconds() < 60 ? 300 : smsCodeProperties.getTtlSeconds();
    }

    private int safeResendIntervalSeconds() {
        return smsCodeProperties.getResendIntervalSeconds() == null || smsCodeProperties.getResendIntervalSeconds() < 1
                ? 60
                : smsCodeProperties.getResendIntervalSeconds();
    }

    private String resolveTemplateParamName() {
        return StringUtils.isEmpty(smsCodeProperties.getTemplateParamName()) ? "code" : smsCodeProperties.getTemplateParamName().trim();
    }

    private String buildCodeKey(String sceneCode, String phoneNumber) {
        return "app:auth:sms:code:" + sceneCode + ":" + phoneNumber;
    }

    private String buildFailedAttemptsKey(String sceneCode, String phoneNumber) {
        return "app:auth:sms:attempts:" + sceneCode + ":" + phoneNumber;
    }

    private String buildPasswordResetIndexKey(String phoneNumber) {
        return "app:auth:sms:reset:index:" + phoneNumber;
    }

    private String buildPasswordResetCodeKey(String verificationId) {
        return "app:auth:sms:reset:code:" + verificationId;
    }

    private String buildPasswordResetStateKey(String verificationId) {
        return "app:auth:sms:reset:state:" + verificationId;
    }

    private String buildPasswordResetAttemptsKey(String verificationId) {
        return "app:auth:sms:reset:attempts:" + verificationId;
    }

    private String buildLockKey(String sceneCode, String phoneNumber) {
        return "app:auth:sms:lock:" + sceneCode + ":" + phoneNumber;
    }
}
