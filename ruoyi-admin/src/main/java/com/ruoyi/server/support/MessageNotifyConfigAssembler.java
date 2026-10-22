package com.ruoyi.server.support;

import com.ruoyi.server.entity.domain.DistMessageNotifyConfig;
import com.ruoyi.server.entity.domain.DistMessageNotifyScene;
import com.ruoyi.server.entity.domain.DistMessageNotifyTemplate;
import com.ruoyi.server.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.server.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.server.entity.dto.DistMessageNotifyTemplateVariableDTO;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.WeChatProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 通知配置默认目录、兼容合并和持久化 DTO 清洗组件。 */
@Component
@RequiredArgsConstructor
public class MessageNotifyConfigAssembler {

    private static final String CONFIG_DESCRIPTION =
        "统一维护订单、订单部门待办、线索、售后、续保、佣金、提现、业绩、系统公告、权益、异常任务、维保改期、技师派单、技师接单提醒、车辆保养、月供逾期、月供到期、门店新人申请、营销主管审批结果、正式双证驳回、门店代理升级申请、代理工作计划和运营督办二十三类消息的触达规则、文案模板与推送时机";
    private static final List<String> SCENE_ORDER = List.of(
        "order", "lead", "after_sale", "insurance_renewal", "commission", "withdrawal", "performance",
        "system_announcement", "benefit", "exception", "order_department_task", "maintenance_appointment_change", "technician_order_assignment",
        "technician_order_reminder",
        "vehicle_maintenance_due",
        "repayment_overdue", "repayment_due_reminder", "store_staff_application",
        "marketing_manager_application_result", "owner_license_formal_doc_rejected",
        "store_agent_upgrade_submitted", "agent_work_plan", "agent_operation_reminder");

    /**
     * 标准场景的唯一变量目录。运行时生产者、模板保存校验和配置页选择器均以这里的 key 为契约，
     * 不能把 storeId 等仅用于权限或路由的内部参数暴露给运营人员。
     */
    private static final Map<String, List<TemplateVariableDefinition>> TEMPLATE_VARIABLE_CATALOG = Map.ofEntries(
        Map.entry("order", variables("orderNo", "订单编号", "customerName", "客户姓名", "orderStatus", "订单状态", "orderRemark", "补充说明")),
        Map.entry("lead", variables("customerName", "客户姓名", "carModelName", "意向车型", "leadStatus", "线索状态")),
        Map.entry("after_sale", variables("serviceNo", "服务单号", "customerName", "客户姓名", "caseTitle", "服务事项", "caseStatus", "处理状态")),
        Map.entry("insurance_renewal", variables("orderNo", "订单编号", "customerName", "客户姓名", "expireDate", "保险到期日", "daysUntilExpiry", "剩余天数")),
        Map.entry("commission", variables("settlementNo", "结算单号", "amount", "金额", "settlementStatus", "结算状态")),
        Map.entry("withdrawal", variables("withdrawalNo", "提现单号", "applicantName", "申请人", "amount", "金额", "withdrawalStatus", "提现状态")),
        Map.entry("performance", variables("period", "统计周期", "amount", "业绩金额")),
        Map.entry("system_announcement", variables("noticeTitle", "公告标题")),
        Map.entry("benefit", variables("benefitName", "权益名称")),
        Map.entry("exception", variables("taskName", "任务名称", "failureReason", "失败原因", "businessNo", "业务编号")),
        Map.entry("order_department_task", variables("orderNo", "订单编号", "departmentName", "处理部门", "taskName", "待办事项")),
        Map.entry("maintenance_appointment_change", variables("orderNo", "订单编号", "changeStatus", "改期状态", "originalDate", "原日期", "originalTime", "原时间", "proposedDate", "拟改日期", "proposedTime", "拟改时间")),
        Map.entry("technician_order_assignment", variables("orderType", "订单类型", "orderNo", "订单编号")),
        Map.entry("technician_order_reminder", variables("storeName", "门店名称", "orderType", "订单类型", "orderNo", "订单编号")),
        Map.entry("vehicle_maintenance_due", variables("vehicleName", "车辆名称", "currentMileage", "当前里程", "targetMileage", "目标里程", "remainingMileage", "剩余里程")),
        Map.entry("repayment_overdue", variables("vehicleName", "车辆名称", "periodNo", "期数", "dueDate", "应还日期")),
        Map.entry("repayment_due_reminder", variables("vehicleName", "车辆名称", "periodNo", "期数", "dueDate", "应还日期")),
        Map.entry("store_staff_application", variables("applicantName", "申请人", "applicationRole", "申请角色", "storeName", "申请门店")),
        Map.entry("marketing_manager_application_result", variables("reviewResult", "审核结果", "reviewRemark", "审核说明")),
        Map.entry("owner_license_formal_doc_rejected", variables("documentName", "资料名称", "reviewRemark", "驳回原因")),
        Map.entry("store_agent_upgrade_submitted", variables("storeName", "申请门店")),
        Map.entry("agent_work_plan", variables("content", "工作计划通知内容")),
        Map.entry("agent_operation_reminder", variables("content", "督办内容"))
    );
    /**
     * 月供场景由金融模块人工触发，但仍必须纳入统一通知配置的完整目录。
     * 否则即使迁移已写入场景表，配置装配时也会将其过滤，Outbox 消费端就无法找到场景并持续重试。
     */
    private static final Map<String, RepaymentSceneDefinition> REPAYMENT_SCENES = Map.of(
        "repayment_overdue", new RepaymentSceneDefinition(
            "月供逾期提醒", "repayment", "月供还款",
            "金融部人工确认以租代购月供逾期或再次催还时通知购车客户",
            "manual_overdue", "金融部人工确认后", "购车客户",
            "月供逾期提醒", "您的{vehicleName}第{periodNo}期月供已逾期，应还日期为{dueDate}，请尽快联系金融部处理。",
            "您的{vehicleName}第{periodNo}期月供已逾期，请登录 App 查看并及时处理。"),
        "repayment_due_reminder", new RepaymentSceneDefinition(
            "月供到期提醒", "repayment", "月供还款",
            "金融部人工提醒以租代购客户提前安排月供还款",
            "manual_before_due", "金融部人工提交后", "购车客户",
            "月供到期提醒", "您的{vehicleName}第{periodNo}期月供应还日期为{dueDate}，请提前安排还款。",
            "您的{vehicleName}第{periodNo}期月供应还日期为{dueDate}，请登录 App 查看并提前安排还款。"));
    private static final Map<String, String> BUSINESS_TYPE_CODE_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "finance_withdrawal",
        "order", "trade_order",
        "lead", "sales_lead",
        "after_sale", "service_after_sale",
        "insurance_renewal", "insurance_policy",
        "commission", "finance_commission",
        "performance", "performance_report",
        "system_announcement", "system_notice",
        "benefit", "benefit_grant",
        "exception", "system_exception"), "maintenance_appointment", "after_sale");
    private static final Map<String, String> SCENE_NAME_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "提现申请",
        "order", "订单通知",
        "lead", "线索提醒",
        "after_sale", "售后通知",
        "insurance_renewal", "续保提醒",
        "commission", "佣金结算",
        "performance", "业绩通知",
        "system_announcement", "系统公告",
        "benefit", "权益通知",
        "exception", "异常任务"), "维保预约改期", "车辆保养提醒");
    private static final Map<String, String> SCENE_DESCRIPTION_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "用于业务员提交佣金提现申请后通知财务部门及时审核与付款，后台铃铛仅向财务部门和超级管理员展示",
        "order", "用于订单提报、支付、交付等关键节点的提醒，确保客户、业务员和管理层同步掌握订单状态",
        "lead", "用于客户选店后自动分配给业务员的线索提醒，帮助业务员及时跟进购车意向",
        "after_sale", "用于售后工单提交、处理、完结等节点提醒，统一售后进度反馈和服务触达",
        "insurance_renewal", "用于门店已交付车辆的保险到期续保提醒，按店长个人开关与提前天数触达",
        "commission", "用于结算单确认和付款完成后的佣金状态提醒，确保业务员可及时核对审核与到账进度",
        "performance", "用于业绩生成、达成播报、结算通知，保障全网业绩信息同步",
        "system_announcement", "用于总部公告、制度更新、活动通知等全局消息统一下发",
        "benefit", "用于权益授予、权益变更和权益到期提醒，统一权益口径和查看入口",
        "exception", "用于系统任务失败、通知投递失败和死信升级，仅生成后台超级管理员告警"),
        "车主或技师发起、确认、拒绝、撤回及系统失效维保预约改期时通知相关双方",
        "车辆进入车主设置的保养里程提醒区间，或售后人工发起提醒");
    private static final Map<String, String> SCENE_TIMING_CODE_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "withdrawal_submitted",
        "order", "order_paid",
        "lead", "lead_assigned",
        "after_sale", "after_sale_created",
        "insurance_renewal", "insurance_expiring_daily",
        "commission", "commission_confirmed_or_paid",
        "performance", "performance_generated",
        "system_announcement", "manual_publish",
        "benefit", "benefit_granted",
        "exception", "system_task_failed"), "appointment_change_status", "mileage_threshold");
    private static final Map<String, String> SCENE_TIMING_NAME_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "业务员提交提现申请并成功冻结台账后立即触发",
        "order", "订单支付后立即触发",
        "lead", "线索分配给业务员后立即触发",
        "after_sale", "售后单提交后立即触发",
        "insurance_renewal", "每日扫描，进入店长设定的提前提醒窗口时触发",
        "commission", "佣金结算确认或付款登记后立即触发",
        "performance", "业绩生成后触发",
        "system_announcement", "公告发布时手动触发",
        "benefit", "权益授予后立即触发",
        "exception", "系统任务或通知投递达到失败阈值后立即触发"),
        "改期状态发生变化后立即触发", "进入保养里程阈值");
    private static final Map<String, String> RECEIVER_SCOPE_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "财务部门及超级管理员",
        "order", "下单客户、归属业务员、直属上级",
        "lead", "线索归属业务员",
        "after_sale", "提单客户、服务顾问、门店负责人",
        "insurance_renewal", "当前门店有效店长",
        "commission", "结算单受益业务员",
        "performance", "业绩归属人、直属上级、总部管理",
        "system_announcement", "按公告指定范围统一触达",
        "benefit", "权益获得人",
        "exception", "仅超级管理员"), "维保订单车主及承接技师", "购车客户");
    private static final Map<String, String> APP_TITLE_TEMPLATE_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "新的佣金提现申请",
        "order", "订单进度通知",
        "lead", "线索提醒",
        "after_sale", "售后服务提醒",
        "insurance_renewal", "车辆续保提醒",
        "commission", "佣金结算通知",
        "performance", "业绩播报通知",
        "system_announcement", "总部公告通知",
        "benefit", "权益通知",
        "exception", "系统异常待处理"), "维保预约时间变更", "您的{vehicleName}需要保养");
    private static final Map<String, String> APP_CONTENT_TEMPLATE_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "业务员 {applicantName} 提交了提现申请 {withdrawalNo}，金额 {amount} 元，请及时审核处理。",
        "order", "订单 {orderNo} {orderStatus}，客户 {customerName}，请及时查看订单详情。",
        "lead", "客户 {customerName} 对 {carModelName} 感兴趣，请及时跟进。",
        "after_sale", "售后单 {serviceNo} 当前状态：{caseStatus}，请及时联系客户 {customerName} 并安排服务。",
        "insurance_renewal", "客户 {customerName} 的车辆保险将于 {expireDate} 到期，距到期 {daysUntilExpiry} 天，请及时跟进续保。",
        "commission", "结算单 {settlementNo} {settlementStatus}，本次佣金金额 {amount} 元，请及时查看。",
        "performance", "您在 {period} 的业绩已生成，本期业绩金额 {amount} 元，请及时查收。",
        "system_announcement", "{noticeTitle} 已发布，请及时查看公告详情并按要求执行。",
        "benefit", "您的 {benefitName} 已生效，请及时查看权益详情。",
        "exception", "系统任务 {taskName} 执行失败：{failureReason}，请及时核查处理。"),
        "维保订单 {orderNo} 的预约改期状态为 {changeStatus}，请及时查看。",
        "当前里程{currentMileage}km，建议在{targetMileage}km保养，剩余{remainingMileage}km。");
    private static final Map<String, String> APP_REDIRECT_PATH_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "/pages/salesman/mine/commission",
        "order", "/pages/salesman/order/index",
        "lead", "/pages/salesman/lead/index",
        "after_sale", "/pages/salesman/workorder/index",
        "insurance_renewal", "/pages/store/reminder/insurance",
        "commission", "/pages/salesman/mine/commission",
        "performance", "/pages/salesman/mine/overview",
        "system_announcement", "/pages/salesman/mine/notifications",
        "benefit", "/pages/salesman/mine/notifications",
        "exception", "/business-outbox"), "/pages/owner/maintenance-order-detail", "/pages/owner/reminder-settings");
    private static final Map<String, String> SMS_CONTENT_EXAMPLE_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "【平台通知】业务员{applicantName}提交提现申请{withdrawalNo}，金额{amount}元，请及时审核处理。",
        "order", "【平台通知】订单{orderNo}已支付成功，请及时跟进客户{customerName}的交付流程。",
        "lead", "【平台通知】客户{customerName}对{carModelName}感兴趣，请及时跟进。",
        "after_sale", "【平台通知】售后单{serviceNo}已提交，请尽快安排处理并联系客户。",
        "insurance_renewal", "【平台通知】客户{customerName}的车辆保险将于{expireDate}到期，请及时跟进续保。",
        "commission", "【平台通知】结算单{settlementNo}{settlementStatus}，本次佣金{amount}元，请登录系统查看明细。",
        "performance", "【平台通知】您在{period}的业绩已生成，金额{amount}元，请及时查看。",
        "system_announcement", "【平台公告】{noticeTitle}已发布，请登录系统查看公告详情。",
        "benefit", "【平台通知】您的{benefitName}已生效，请登录系统查看详情。",
        "exception", "【系统告警】任务{taskName}执行失败，请管理员登录后台核查。"),
        "【平台通知】维保订单{orderNo}预约改期状态为{changeStatus}，请登录 App 查看。",
        "您的{vehicleName}当前里程{currentMileage}km，建议在{targetMileage}km保养。");
    private static final Map<String, String> WECHAT_CONTENT_EXAMPLE_MAP = withMaintenanceScenes(Map.of(
        "withdrawal", "关键词建议：提现申请单号、申请人、申请金额、提交时间",
        "order", "关键词建议：订单编号、客户姓名、支付状态、提醒时间",
        "lead", "关键词建议：客户姓名、意向车型、门店、分配时间",
        "after_sale", "关键词建议：售后单号、服务类型、处理进度、客服提示",
        "insurance_renewal", "关键词建议：客户姓名、订单编号、保险到期日、剩余天数",
        "commission", "关键词建议：结算单号、佣金金额、确认或付款状态、处理时间",
        "performance", "关键词建议：统计周期、业绩金额、达成率、生成时间",
        "system_announcement", "关键词建议：公告标题、公告摘要、发布部门、发布时间",
        "benefit", "关键词建议：权益名称、权益状态、生效时间、到期时间",
        "exception", "关键词建议：任务名称、失败原因、失败时间、业务事件编号"),
        "关键词建议：订单编号、原时间、拟改时间、改期状态",
        "车辆：{vehicleName}；当前里程：{currentMileage}km；建议保养：{targetMileage}km");

    private static Map<String, String> withMaintenanceScenes(Map<String, String> source,
                                                              String appointmentValue,
                                                              String maintenanceDueValue) {
        Map<String, String> result = new LinkedHashMap<>(source);
        result.put("maintenance_appointment_change", appointmentValue);
        result.put("vehicle_maintenance_due", maintenanceDueValue);
        return Map.copyOf(result);
    }

    private final WeChatProperties weChatProperties;

    public void validate(DistMessageNotifyConfigDTO dto) {
        if (dto == null) {
            throw new ServiceException("消息通知配置不能为空");
        }
        if (dto.getSceneConfigs() == null || dto.getSceneConfigs().size() != SCENE_ORDER.size()) {
            throw new ServiceException("通知场景配置必须完整覆盖全部标准通知场景");
        }
        Map<String, DistMessageNotifySceneDTO> sceneMap = new LinkedHashMap<>();
        for (DistMessageNotifySceneDTO scene : dto.getSceneConfigs()) {
            if (scene == null || !SCENE_ORDER.contains(scene.getSceneCode())) {
                throw new ServiceException("存在不支持的通知场景: "
                    + (scene == null ? null : scene.getSceneCode()));
            }
            if (sceneMap.put(scene.getSceneCode(), scene) != null) {
                throw new ServiceException("通知场景存在重复配置: " + scene.getSceneCode());
            }
        }
        for (String sceneCode : SCENE_ORDER) {
            if (!sceneMap.containsKey(sceneCode)) {
                throw new ServiceException("缺少通知场景配置: " + sceneName(sceneCode));
            }
        }
        for (DistMessageNotifySceneDTO scene : sceneMap.values()) {
            validateTemplateField(scene, "APP 标题模板", scene.getAppPushTitleTemplate());
            validateTemplateField(scene, "APP 内容模板", scene.getAppPushContentTemplate());
            // 短信示例仅用于核对阿里云模板参数，但其中的变量键仍必须能由业务代码稳定提供。
            validateTemplateField(scene, "短信示例文案", scene.getSmsContentExample());
        }
    }

    public DistMessageNotifyConfigDTO defaultConfig(String noticeBarText) {
        DistMessageNotifyConfigDTO config = new DistMessageNotifyConfigDTO();
        config.setConfigEnabled(true);
        config.setAppPushEnabled(true);
        // 外部通道只在总部明确配置并启用后发送，首次初始化不得直接触发短信或微信消息。
        config.setSmsEnabled(false);
        config.setWechatEnabled(false);
        config.setSceneConfigs(buildDefaultScenes());
        config.setConfigDescription(CONFIG_DESCRIPTION);
        config.setNoticeBarText(noticeBarText);
        config.setAliyunConfigured(false);
        config.setAliyunTemplateScenes(new ArrayList<>());
        config.setWechatConfigured(false);
        config.setWechatTemplateScenes(new ArrayList<>());
        return config;
    }

    public DistMessageNotifyConfigDTO mergeWithDefault(
        DistMessageNotifyConfig dbConfig,
        List<DistMessageNotifyScene> dbScenes,
        Map<String, DistMessageNotifyTemplate> smsTemplateMap,
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap,
        String noticeBarText
    ) {
        DistMessageNotifyConfigDTO config = defaultConfig(noticeBarText);
        if (dbConfig == null) {
            return applyTemplateOverrides(config, smsTemplateMap, wechatTemplateMap);
        }
        config.setConfigEnabled(intToBool(dbConfig.getConfigEnabled(), true));
        config.setAppPushEnabled(intToBool(dbConfig.getAppPushEnabled(), true));
        config.setSmsEnabled(intToBool(dbConfig.getSmsEnabled(), false));
        config.setWechatEnabled(intToBool(dbConfig.getWechatEnabled(), false));

        Map<String, DistMessageNotifySceneDTO> parsedMap = new LinkedHashMap<>();
        if (dbScenes != null) {
            for (DistMessageNotifyScene item : dbScenes) {
                if (item != null && StringUtils.isNotEmpty(item.getSceneCode())) {
                    parsedMap.put(item.getSceneCode(), toSceneDTO(item));
                }
            }
        }
        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            boolean appEnabled = !"exception".equals(sceneCode);
            DistMessageNotifySceneDTO target = buildScene(sceneCode, appEnabled, false, false);
            mergeScene(target, parsedMap.get(sceneCode));
            if ("maintenance_appointment_change".equals(sceneCode)) {
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setWechatEnabled(false);
            }
            if ("technician_order_assignment".equals(sceneCode)) {
                // 派单成功即需在技师收件箱留痕，不能受历史配置或旧版配置页遗漏该场景的影响。
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            if ("technician_order_reminder".equals(sceneCode)) {
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            if ("marketing_manager_application_result".equals(sceneCode)) {
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            if ("agent_operation_reminder".equals(sceneCode)) {
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            scenes.add(target);
        }
        config.setSceneConfigs(scenes);
        return applyTemplateOverrides(config, smsTemplateMap, wechatTemplateMap);
    }

    public DistMessageNotifyConfigDTO normalizePersistConfig(DistMessageNotifyConfigDTO dto) {
        DistMessageNotifyConfigDTO persist = new DistMessageNotifyConfigDTO();
        persist.setConfigEnabled(dto.getConfigEnabled());
        persist.setAppPushEnabled(dto.getAppPushEnabled());
        persist.setSmsEnabled(dto.getSmsEnabled());
        persist.setWechatEnabled(dto.getWechatEnabled());
        persist.setConfigDescription(CONFIG_DESCRIPTION);
        persist.setNoticeBarText(trimOrEmpty(dto.getNoticeBarText()));

        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            DistMessageNotifySceneDTO source = dto.getSceneConfigs().stream()
                .filter(item -> sceneCode.equals(item.getSceneCode()))
                .findFirst()
                .orElseThrow(() -> new ServiceException(
                    "缺少通知场景配置: " + sceneName(sceneCode)));
            DistMessageNotifySceneDTO target = buildScene(sceneCode,
                source.getAppPushEnabled(), source.getSmsEnabled(), source.getWechatEnabled());
            mergeScene(target, source);
            target.setSceneEnabled(source.getSceneEnabled());
            if ("maintenance_appointment_change".equals(sceneCode)) {
                // 改期站内消息属于业务审计的一部分，配置页不得关闭；外部短信仍保留独立开关。
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setWechatEnabled(false);
            }
            if ("technician_order_assignment".equals(sceneCode)) {
                // 技师派单只生成个人站内消息，避免管理端误开外部渠道后重复触达或消耗第三方额度。
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            if ("technician_order_reminder".equals(sceneCode)) {
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            if ("marketing_manager_application_result".equals(sceneCode)) {
                // 审批结果属于申请人个人站内信，不允许误开外部渠道造成重复触达。
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            if ("agent_operation_reminder".equals(sceneCode)) {
                // 运营督办只生成下级代理的站内消息，配置页不得误开短信或微信渠道。
                target.setSceneEnabled(true);
                target.setAppPushEnabled(true);
                target.setSmsEnabled(false);
                target.setWechatEnabled(false);
            }
            target.setSortOrder(source.getSortOrder());
            scenes.add(target);
        }
        persist.setSceneConfigs(scenes);
        return persist;
    }

    public DistMessageNotifyScene toSceneEntity(Long configId, DistMessageNotifySceneDTO dto) {
        DistMessageNotifyScene scene = new DistMessageNotifyScene();
        scene.setConfigId(configId);
        scene.setSceneCode(dto.getSceneCode());
        scene.setSceneName(dto.getSceneName());
        scene.setBusinessTypeCode(dto.getBusinessTypeCode());
        scene.setBusinessTypeName(dto.getBusinessTypeName());
        scene.setSceneDescription(dto.getSceneDescription());
        scene.setTriggerTimingCode(dto.getTriggerTimingCode());
        scene.setTriggerTimingName(dto.getTriggerTimingName());
        scene.setReceiverScope(dto.getReceiverScope());
        scene.setSceneEnabled(boolToInt(dto.getSceneEnabled()));
        scene.setAppPushEnabled(boolToInt(dto.getAppPushEnabled()));
        scene.setAppPushTitleTemplate(dto.getAppPushTitleTemplate());
        scene.setAppPushContentTemplate(dto.getAppPushContentTemplate());
        scene.setAppPushRedirectPath(dto.getAppPushRedirectPath());
        scene.setSmsEnabled(boolToInt(dto.getSmsEnabled()));
        scene.setSmsSignName(dto.getSmsSignName());
        scene.setSmsTemplateCode(dto.getSmsTemplateCode());
        scene.setSmsContentExample(dto.getSmsContentExample());
        scene.setWechatEnabled(boolToInt(dto.getWechatEnabled()));
        scene.setWechatTemplateId(dto.getWechatTemplateId());
        scene.setWechatPagePath(dto.getWechatPagePath());
        scene.setWechatContentExample(dto.getWechatContentExample());
        scene.setSortOrder(dto.getSortOrder());
        scene.setRemark(dto.getRemark());
        return scene;
    }

    public Integer boolToInt(Boolean value) {
        return Boolean.TRUE.equals(value) ? 1 : 0;
    }

    public Boolean intToBool(Integer value, boolean defaultValue) {
        return value == null ? defaultValue : Integer.valueOf(1).equals(value);
    }

    private List<DistMessageNotifySceneDTO> buildDefaultScenes() {
        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            boolean appEnabled = !"exception".equals(sceneCode);
            scenes.add(buildScene(sceneCode, appEnabled, false, false));
        }
        return scenes;
    }

    private DistMessageNotifySceneDTO buildScene(String sceneCode, Boolean appPushEnabled,
                                                  Boolean smsEnabled, Boolean wechatEnabled) {
        if ("order_department_task".equals(sceneCode)) {
            return withTemplateVariables(buildOrderDepartmentTaskScene());
        }
        if ("store_staff_application".equals(sceneCode)) {
            return withTemplateVariables(buildStoreStaffApplicationScene());
        }
        if ("store_agent_upgrade_submitted".equals(sceneCode)) {
            return withTemplateVariables(buildStoreAgentUpgradeSubmittedScene());
        }
        if ("marketing_manager_application_result".equals(sceneCode)) {
            return withTemplateVariables(buildMarketingManagerApplicationResultScene());
        }
        if ("owner_license_formal_doc_rejected".equals(sceneCode)) {
            return withTemplateVariables(buildFormalDocumentRejectedScene());
        }
        if ("technician_order_assignment".equals(sceneCode)) {
            return withTemplateVariables(buildTechnicianOrderAssignmentScene());
        }
        if ("technician_order_reminder".equals(sceneCode)) {
            return withTemplateVariables(buildTechnicianOrderReminderScene());
        }
        if ("agent_work_plan".equals(sceneCode)) {
            return withTemplateVariables(buildAgentWorkPlanScene());
        }
        if ("agent_operation_reminder".equals(sceneCode)) {
            return withTemplateVariables(buildAgentOperationReminderScene());
        }
        RepaymentSceneDefinition repaymentScene = REPAYMENT_SCENES.get(sceneCode);
        if (repaymentScene != null) {
            return withTemplateVariables(buildRepaymentScene(sceneCode, repaymentScene));
        }
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode(sceneCode);
        scene.setSceneName(SCENE_NAME_MAP.get(sceneCode));
        scene.setBusinessTypeCode(BUSINESS_TYPE_CODE_MAP.get(sceneCode));
        scene.setBusinessTypeName(SCENE_NAME_MAP.get(sceneCode));
        scene.setSceneDescription(SCENE_DESCRIPTION_MAP.get(sceneCode));
        scene.setTriggerTimingCode(SCENE_TIMING_CODE_MAP.get(sceneCode));
        scene.setTriggerTimingName(SCENE_TIMING_NAME_MAP.get(sceneCode));
        scene.setReceiverScope(RECEIVER_SCOPE_MAP.get(sceneCode));
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(appPushEnabled);
        scene.setAppPushTitleTemplate(APP_TITLE_TEMPLATE_MAP.get(sceneCode));
        scene.setAppPushContentTemplate(APP_CONTENT_TEMPLATE_MAP.get(sceneCode));
        scene.setAppPushRedirectPath(APP_REDIRECT_PATH_MAP.get(sceneCode));
        scene.setSmsEnabled(smsEnabled);
        scene.setSmsContentExample(SMS_CONTENT_EXAMPLE_MAP.get(sceneCode));
        scene.setWechatEnabled(wechatEnabled);
        scene.setWechatTemplateId(weChatProperties.getTemplateId(sceneCode));
        scene.setWechatPagePath(StringUtils.isNotEmpty(weChatProperties.getPagePath(sceneCode))
            ? weChatProperties.getPagePath(sceneCode) : APP_REDIRECT_PATH_MAP.get(sceneCode));
        scene.setWechatContentExample(WECHAT_CONTENT_EXAMPLE_MAP.get(sceneCode));
        scene.setSortOrder(SCENE_ORDER.indexOf(sceneCode) + 1);
        scene.setRemark("支持总部统一调整触达规则与文案模板");
        return withTemplateVariables(scene);
    }

    /** 订单部门待办只生成后台部门收件箱消息，避免被普通订单场景的客户/业务员收件规则误投递。 */
    private DistMessageNotifySceneDTO buildOrderDepartmentTaskScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("order_department_task");
        scene.setSceneName("订单部门待办");
        scene.setBusinessTypeCode("car_order");
        scene.setBusinessTypeName("订单部门协同");
        scene.setSceneDescription("订单进入部门处理节点后，向对应部门生成后台待办通知");
        scene.setTriggerTimingCode("order_department_task_created");
        scene.setTriggerTimingName("订单部门待办生成后");
        scene.setReceiverScope("对应处理部门和超级管理员");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("订单部门待办");
        scene.setAppPushContentTemplate("订单{orderNo}有新的{taskName}待办，请及时处理。");
        scene.setAppPushRedirectPath("/dist/order/detail");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample("本场景不发送短信");
        scene.setWechatEnabled(false);
        scene.setWechatPagePath("/dist/order/detail");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf("order_department_task") + 1);
        scene.setRemark("仅生成后台部门待办；短信和微信固定关闭");
        return scene;
    }

    private DistMessageNotifySceneDTO buildFormalDocumentRejectedScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("owner_license_formal_doc_rejected");
        scene.setSceneName("正式双证驳回");
        scene.setBusinessTypeCode("car_order_license");
        scene.setBusinessTypeName("车辆牌证");
        scene.setSceneDescription("牌证部驳回车主正式双证后，提醒车主重新上传对应资料");
        scene.setTriggerTimingCode("formal_document_rejected");
        scene.setTriggerTimingName("正式双证逐项审核驳回后立即触发");
        scene.setReceiverScope("购车客户");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("正式上牌资料需重新上传");
        scene.setAppPushContentTemplate("您的{documentName}未通过审核，原因：{reviewRemark}。请进入牌证办理页面重新上传。");
        scene.setAppPushRedirectPath("/pages/owner/license-application");
        scene.setSmsEnabled(false);
        scene.setWechatEnabled(false);
        scene.setSortOrder(SCENE_ORDER.indexOf("owner_license_formal_doc_rejected") + 1);
        scene.setRemark("仅生成车主 App 站内信，不发送短信和微信");
        return scene;
    }

    /** 代理工作计划仅生成代理端站内消息，不发送短信或微信通知。 */
    private DistMessageNotifySceneDTO buildAgentWorkPlanScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("agent_work_plan");
        scene.setSceneName("代理工作计划");
        scene.setBusinessTypeCode("agent_work_plan");
        scene.setBusinessTypeName("代理工作计划");
        scene.setSceneDescription("工作计划审批、驳回、取消及执行状态变化后提醒计划所属代理");
        scene.setTriggerTimingCode("status_changed");
        scene.setTriggerTimingName("工作计划状态变化后");
        scene.setReceiverScope("计划所属代理");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("代理工作计划通知");
        scene.setAppPushContentTemplate("{content}");
        scene.setAppPushRedirectPath("/pages-sub/agent/work-plans");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample("本场景不发送短信");
        scene.setWechatEnabled(false);
        scene.setWechatPagePath("/pages-sub/agent/work-plans");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf("agent_work_plan") + 1);
        scene.setRemark("仅生成代理端个人站内通知，不发送短信和微信");
        return scene;
    }

    /** 运营督办只生成直属下级代理的个人站内消息，不使用短信或微信渠道。 */
    private DistMessageNotifySceneDTO buildAgentOperationReminderScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("agent_operation_reminder");
        scene.setSceneName("运营督办");
        scene.setBusinessTypeCode("agent_reminder");
        scene.setBusinessTypeName("运营督办");
        scene.setSceneDescription("直属上级向下级代理发起督办后，在代理消息中心生成站内消息");
        scene.setTriggerTimingCode("reminder_created");
        scene.setTriggerTimingName("上级代理发起督办后");
        scene.setReceiverScope("督办接收代理");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("收到运营督办");
        scene.setAppPushContentTemplate("{content}");
        scene.setAppPushRedirectPath("/pages-sub/agent/notifications");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample("本场景不发送短信");
        scene.setWechatEnabled(false);
        scene.setWechatPagePath("/pages-sub/agent/notifications");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf("agent_operation_reminder") + 1);
        scene.setRemark("仅生成代理端个人站内通知，不发送短信和微信");
        return scene;
    }

    /** 技师派单仅需写入被指派技师的个人通知中心，不应进入外部消息渠道。 */
    private DistMessageNotifySceneDTO buildTechnicianOrderAssignmentScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("technician_order_assignment");
        scene.setSceneName("技师服务派单");
        scene.setBusinessTypeCode("technician_order");
        scene.setBusinessTypeName("技师服务订单");
        scene.setSceneDescription("后台人工派单或系统自动派单成功后，向被指派技师生成个人站内消息");
        scene.setTriggerTimingCode("order_assigned");
        scene.setTriggerTimingName("服务订单指派成功后");
        scene.setReceiverScope("被指派技师");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("收到新的服务派单");
        scene.setAppPushContentTemplate("您收到一笔{orderType}派单，订单号：{orderNo}，请及时确认。");
        scene.setAppPushRedirectPath("/pages/owner/technician-service");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample("您收到新的服务派单，请登录 App 查看。");
        scene.setWechatEnabled(false);
        scene.setWechatPagePath("/pages/owner/technician-service");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf("technician_order_assignment") + 1);
        scene.setRemark("仅生成 App 个人站内消息，不生成后台待办，短信和微信固定关闭");
        return scene;
    }

    /** 技师接单提醒只生成个人站内消息，短信和微信固定关闭。 */
    private DistMessageNotifySceneDTO buildTechnicianOrderReminderScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("technician_order_reminder");
        scene.setSceneName("技师接单提醒");
        scene.setBusinessTypeCode("technician_order");
        scene.setBusinessTypeName("技师服务订单");
        scene.setSceneDescription("门店催办已指派但尚未确认接单的技师");
        scene.setTriggerTimingCode("store_manual_reminder");
        scene.setTriggerTimingName("门店手动提醒时");
        scene.setReceiverScope("被指派技师");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("请及时确认服务接单");
        scene.setAppPushContentTemplate("门店提醒您确认{orderType}订单，订单号：{orderNo}，请及时确认接单。");
        scene.setAppPushRedirectPath("/pages/owner/technician-service");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample("本场景不发送短信");
        scene.setWechatEnabled(false);
        scene.setWechatPagePath("/pages/owner/technician-service");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf("technician_order_reminder") + 1);
        scene.setRemark("仅生成 App 个人站内消息，五分钟频控，不发送短信和微信");
        return scene;
    }

    /**
     * 两类月供提醒的站内消息必须固定开启，短信和微信均默认关闭；短信模板审核并启用后，
     * 才由模板表覆盖短信开关和模板编码，不能沿用普通场景默认开启外部渠道的策略。
     */
    private DistMessageNotifySceneDTO buildRepaymentScene(String sceneCode, RepaymentSceneDefinition definition) {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode(sceneCode);
        scene.setSceneName(definition.sceneName());
        scene.setBusinessTypeCode(definition.businessTypeCode());
        scene.setBusinessTypeName(definition.businessTypeName());
        scene.setSceneDescription(definition.sceneDescription());
        scene.setTriggerTimingCode(definition.triggerTimingCode());
        scene.setTriggerTimingName(definition.triggerTimingName());
        scene.setReceiverScope(definition.receiverScope());
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate(definition.appPushTitleTemplate());
        scene.setAppPushContentTemplate(definition.appPushContentTemplate());
        scene.setAppPushRedirectPath("/pages/owner/monthly-deduction");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample(definition.smsContentExample());
        scene.setWechatEnabled(false);
        scene.setWechatTemplateId(null);
        scene.setWechatPagePath("/pages/owner/monthly-deduction");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf(sceneCode) + 1);
        scene.setRemark("站内通知固定生成；短信配置模板后可按需开启；不发送微信");
        return scene;
    }

    /** 新人申请只在店长 App 内展示，默认不触发短信、微信或后台铃铛。 */
    private DistMessageNotifySceneDTO buildStoreStaffApplicationScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("store_staff_application");
        scene.setSceneName("门店新人申请");
        scene.setBusinessTypeCode("store_staff");
        scene.setBusinessTypeName("门店人员");
        scene.setSceneDescription("业务员或销售主管提交门店申请后，提醒对应门店当前店长审核");
        scene.setTriggerTimingCode("staff_application_submitted");
        scene.setTriggerTimingName("新人申请提交后");
        scene.setReceiverScope("申请门店当前启用店长");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("新的门店新人申请");
        scene.setAppPushContentTemplate("{applicantName}申请成为{applicationRole}，加入{storeName}，请进入人员列表审核。");
        scene.setAppPushRedirectPath("/pages/store/manage/staff-list");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample("本场景不发送短信");
        scene.setWechatEnabled(false);
        scene.setWechatPagePath("/pages/store/manage/staff-list");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf("store_staff_application") + 1);
        scene.setRemark("App 站内新人申请提醒，进入人员列表后按接收人维度标记已读");
        return scene;
    }

    /** 区域资格申请提交后使用数据库中的场景开关和文案，保留后台审核提醒的配置入口。 */
    private DistMessageNotifySceneDTO buildStoreAgentUpgradeSubmittedScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("store_agent_upgrade_submitted");
        scene.setSceneName("门店代理升级申请");
        scene.setBusinessTypeCode("store_agent_upgrade");
        scene.setBusinessTypeName("门店升级代理");
        scene.setSceneDescription("门店提交区域公司资格申请后提醒后台审核人员");
        scene.setTriggerTimingCode("submitted");
        scene.setTriggerTimingName("申请提交后");
        scene.setReceiverScope("后台审核部门");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("门店代理升级申请");
        scene.setAppPushContentTemplate("门店 {storeName} 已提交代理升级申请，请及时审核。");
        scene.setAppPushRedirectPath("/distCompanyAgent/storeAgentUpgrade");
        scene.setSmsEnabled(false);
        scene.setWechatEnabled(false);
        scene.setSortOrder(SCENE_ORDER.indexOf("store_agent_upgrade_submitted") + 1);
        scene.setRemark("仅用于后台审核提醒，不向申请门店发送短信或微信消息");
        return scene;
    }

    /** 营销主管审批结果只发给申请本人，避免与门店店长的新人待审核提醒混用同一场景。 */
    private DistMessageNotifySceneDTO buildMarketingManagerApplicationResultScene() {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode("marketing_manager_application_result");
        scene.setSceneName("营销主管审批结果");
        scene.setBusinessTypeCode("marketing_manager_application");
        scene.setBusinessTypeName("营销主管申请");
        scene.setSceneDescription("门店完成营销主管申请审核后，将审核结果和说明通知申请人");
        scene.setTriggerTimingCode("marketing_manager_application_reviewed");
        scene.setTriggerTimingName("营销主管申请审核完成后");
        scene.setReceiverScope("营销主管申请人");
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(true);
        scene.setAppPushTitleTemplate("营销主管申请审核结果");
        scene.setAppPushContentTemplate("您的营销主管申请审核结果：{reviewResult}。{reviewRemark}");
        scene.setAppPushRedirectPath("/pages/owner/manager-store-application");
        scene.setSmsEnabled(false);
        scene.setSmsContentExample("本场景不发送短信");
        scene.setWechatEnabled(false);
        scene.setWechatPagePath("/pages/owner/manager-store-application");
        scene.setWechatContentExample("本场景不发送微信订阅消息");
        scene.setSortOrder(SCENE_ORDER.indexOf("marketing_manager_application_result") + 1);
        scene.setRemark("仅生成营销主管申请人的 App 站内消息，不发送短信和微信");
        return scene;
    }

    private String sceneName(String sceneCode) {
        RepaymentSceneDefinition repaymentScene = REPAYMENT_SCENES.get(sceneCode);
        if ("store_staff_application".equals(sceneCode)) return "门店新人申请";
        if ("store_agent_upgrade_submitted".equals(sceneCode)) return "门店代理升级申请";
        if ("marketing_manager_application_result".equals(sceneCode)) return "营销主管审批结果";
        if ("technician_order_assignment".equals(sceneCode)) return "技师服务派单";
        if ("technician_order_reminder".equals(sceneCode)) return "技师接单提醒";
        if ("agent_work_plan".equals(sceneCode)) return "代理工作计划";
        if ("agent_operation_reminder".equals(sceneCode)) return "运营督办";
        return repaymentScene == null ? SCENE_NAME_MAP.get(sceneCode) : repaymentScene.sceneName();
    }

    private DistMessageNotifySceneDTO withTemplateVariables(DistMessageNotifySceneDTO scene) {
        List<DistMessageNotifyTemplateVariableDTO> variables = new ArrayList<>();
        for (TemplateVariableDefinition variable : TEMPLATE_VARIABLE_CATALOG
            .getOrDefault(scene.getSceneCode(), List.of())) {
            variables.add(new DistMessageNotifyTemplateVariableDTO(variable.key(), variable.label()));
        }
        scene.setTemplateVariables(variables);
        return scene;
    }

    private void validateTemplateField(DistMessageNotifySceneDTO scene, String fieldName, String template) {
        if (StringUtils.isEmpty(template)) {
            return;
        }
        Set<String> allowedKeys = new HashSet<>();
        for (TemplateVariableDefinition variable : TEMPLATE_VARIABLE_CATALOG
            .getOrDefault(scene.getSceneCode(), List.of())) {
            allowedKeys.add(variable.key());
        }
        for (int index = 0; index < template.length(); index++) {
            char current = template.charAt(index);
            if (current == '}') {
                throw templateFormatException(scene, fieldName);
            }
            if (current != '{') {
                continue;
            }
            int closingIndex = template.indexOf('}', index + 1);
            if (closingIndex < 0) {
                throw templateFormatException(scene, fieldName);
            }
            String key = template.substring(index + 1, closingIndex);
            if (key.isEmpty() || key.indexOf('{') >= 0 || key.indexOf('}') >= 0) {
                throw templateFormatException(scene, fieldName);
            }
            if (!allowedKeys.contains(key)) {
                throw new ServiceException("场景「" + scene.getSceneName() + "」的" + fieldName
                    + "包含不支持的变量 {" + key + "}");
            }
            index = closingIndex;
        }
    }

    private ServiceException templateFormatException(DistMessageNotifySceneDTO scene, String fieldName) {
        return new ServiceException("场景「" + scene.getSceneName() + "」的" + fieldName
            + "占位符格式错误，不允许空变量、未闭合括号、嵌套括号或孤立右括号");
    }

    private static List<TemplateVariableDefinition> variables(String... values) {
        if (values.length % 2 != 0) {
            throw new IllegalArgumentException("模板变量目录必须以键值对定义");
        }
        List<TemplateVariableDefinition> result = new ArrayList<>();
        for (int index = 0; index < values.length; index += 2) {
            result.add(new TemplateVariableDefinition(values[index], values[index + 1]));
        }
        return List.copyOf(result);
    }

    private record RepaymentSceneDefinition(
        String sceneName,
        String businessTypeCode,
        String businessTypeName,
        String sceneDescription,
        String triggerTimingCode,
        String triggerTimingName,
        String receiverScope,
        String appPushTitleTemplate,
        String appPushContentTemplate,
        String smsContentExample
    ) {
    }

    private record TemplateVariableDefinition(String key, String label) {
    }

    private void mergeScene(DistMessageNotifySceneDTO target, DistMessageNotifySceneDTO source) {
        if (source == null) {
            return;
        }
        target.setSceneName(trimOrDefault(source.getSceneName(), target.getSceneName()));
        target.setBusinessTypeCode(trimOrDefault(source.getBusinessTypeCode(), target.getBusinessTypeCode()));
        target.setBusinessTypeName(trimOrDefault(source.getBusinessTypeName(), target.getBusinessTypeName()));
        target.setSceneDescription(trimOrDefault(source.getSceneDescription(), target.getSceneDescription()));
        target.setTriggerTimingCode(trimOrDefault(source.getTriggerTimingCode(), target.getTriggerTimingCode()));
        target.setTriggerTimingName(trimOrDefault(source.getTriggerTimingName(), target.getTriggerTimingName()));
        target.setReceiverScope(trimOrDefault(source.getReceiverScope(), target.getReceiverScope()));
        target.setSceneEnabled(defaultIfNull(source.getSceneEnabled(), target.getSceneEnabled()));
        target.setAppPushEnabled(defaultIfNull(source.getAppPushEnabled(), target.getAppPushEnabled()));
        target.setAppPushTitleTemplate(trimOrDefault(
            source.getAppPushTitleTemplate(), target.getAppPushTitleTemplate()));
        target.setAppPushContentTemplate(trimOrDefault(
            source.getAppPushContentTemplate(), target.getAppPushContentTemplate()));
        target.setAppPushRedirectPath(trimOrDefault(
            source.getAppPushRedirectPath(), target.getAppPushRedirectPath()));
        target.setSmsEnabled(defaultIfNull(source.getSmsEnabled(), target.getSmsEnabled()));
        target.setSmsSignName(trimOrDefault(source.getSmsSignName(), target.getSmsSignName()));
        target.setSmsTemplateCode(trimOrDefault(source.getSmsTemplateCode(), target.getSmsTemplateCode()));
        target.setSmsContentExample(trimOrDefault(source.getSmsContentExample(), target.getSmsContentExample()));
        target.setWechatEnabled(defaultIfNull(source.getWechatEnabled(), target.getWechatEnabled()));
        target.setWechatTemplateId(trimOrDefault(source.getWechatTemplateId(), target.getWechatTemplateId()));
        target.setWechatPagePath(trimOrDefault(source.getWechatPagePath(), target.getWechatPagePath()));
        target.setWechatContentExample(trimOrDefault(
            source.getWechatContentExample(), target.getWechatContentExample()));
        target.setSortOrder(source.getSortOrder() == null ? target.getSortOrder() : source.getSortOrder());
        target.setRemark(trimOrDefault(source.getRemark(), target.getRemark()));
    }

    private DistMessageNotifySceneDTO toSceneDTO(DistMessageNotifyScene scene) {
        DistMessageNotifySceneDTO dto = new DistMessageNotifySceneDTO();
        dto.setSceneCode(scene.getSceneCode());
        dto.setSceneName(scene.getSceneName());
        dto.setBusinessTypeCode(scene.getBusinessTypeCode());
        dto.setBusinessTypeName(scene.getBusinessTypeName());
        dto.setSceneDescription(scene.getSceneDescription());
        dto.setTriggerTimingCode(scene.getTriggerTimingCode());
        dto.setTriggerTimingName(scene.getTriggerTimingName());
        dto.setReceiverScope(scene.getReceiverScope());
        dto.setSceneEnabled(intToBool(scene.getSceneEnabled(), true));
        dto.setAppPushEnabled(intToBool(scene.getAppPushEnabled(), true));
        dto.setAppPushTitleTemplate(scene.getAppPushTitleTemplate());
        dto.setAppPushContentTemplate(scene.getAppPushContentTemplate());
        dto.setAppPushRedirectPath(scene.getAppPushRedirectPath());
        dto.setSmsEnabled(intToBool(scene.getSmsEnabled(), false));
        dto.setSmsSignName(scene.getSmsSignName());
        dto.setSmsTemplateCode(scene.getSmsTemplateCode());
        dto.setSmsContentExample(scene.getSmsContentExample());
        dto.setWechatEnabled(intToBool(scene.getWechatEnabled(), false));
        dto.setWechatTemplateId(scene.getWechatTemplateId());
        dto.setWechatPagePath(scene.getWechatPagePath());
        dto.setWechatContentExample(scene.getWechatContentExample());
        dto.setSortOrder(scene.getSortOrder());
        dto.setRemark(scene.getRemark());
        return dto;
    }

    private DistMessageNotifyConfigDTO applyTemplateOverrides(
        DistMessageNotifyConfigDTO config,
        Map<String, DistMessageNotifyTemplate> smsTemplateMap,
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap
    ) {
        for (DistMessageNotifySceneDTO scene : config.getSceneConfigs()) {
            DistMessageNotifyTemplate sms = smsTemplateMap.get(scene.getSceneCode());
            if (sms != null) {
                scene.setSmsEnabled(intToBool(sms.getTemplateEnabled(), Boolean.TRUE.equals(scene.getSmsEnabled())));
                scene.setSmsSignName(trimNullable(sms.getSignName(), scene.getSmsSignName()));
                scene.setSmsTemplateCode(trimNullable(sms.getTemplateCode(), scene.getSmsTemplateCode()));
                scene.setSmsContentExample(trimNullable(
                    sms.getContentExample(), scene.getSmsContentExample()));
                scene.setSortOrder(sms.getSortOrder() == null ? scene.getSortOrder() : sms.getSortOrder());
            }
            DistMessageNotifyTemplate wechat = wechatTemplateMap.get(scene.getSceneCode());
            if (wechat != null) {
                scene.setWechatEnabled(intToBool(
                    wechat.getTemplateEnabled(), Boolean.TRUE.equals(scene.getWechatEnabled())));
                scene.setWechatTemplateId(trimNullable(
                    wechat.getTemplateCode(), scene.getWechatTemplateId()));
                scene.setWechatPagePath(trimNullable(
                    wechat.getPagePath(), scene.getWechatPagePath()));
                scene.setWechatContentExample(trimNullable(
                    wechat.getContentExample(), scene.getWechatContentExample()));
                scene.setSortOrder(wechat.getSortOrder() == null ? scene.getSortOrder() : wechat.getSortOrder());
            }
        }
        return config;
    }

    private String trimOrDefault(String value, String defaultValue) {
        return StringUtils.isNotEmpty(value) ? value.trim() : defaultValue;
    }

    /** 历史模板表允许用空串显式清空渠道字段，只有 null 才表示“不覆盖”。 */
    private String trimNullable(String value, String defaultValue) {
        return value == null ? defaultValue : value.trim();
    }

    private String trimOrEmpty(String value) {
        return StringUtils.isNotEmpty(value) ? value.trim() : StringUtils.EMPTY;
    }

    private Boolean defaultIfNull(Boolean value, Boolean defaultValue) {
        return value == null ? defaultValue : value;
    }
}
