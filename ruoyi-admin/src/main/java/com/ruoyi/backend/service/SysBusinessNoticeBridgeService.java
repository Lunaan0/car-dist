package com.ruoyi.backend.service;

import java.util.List;
import java.util.Objects;
import com.ruoyi.backend.mapper.SysBusinessNoticeMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysNotice;
import com.ruoyi.system.service.ISysNoticeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

/**
 * 将业务员端、门店端共同使用的通知场景同步到若依后台公告。
 *
 * <p>后台不另建收件箱或已读表。业务通知创建为 sys_notice，顶部铃铛继续使用若依原有
 * listTop、markRead 和 markReadAll 接口；场景与业务单号的唯一关联保证同一业务事件向多名
 * App 收件人分发时，后台只出现一条通知。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SysBusinessNoticeBridgeService
{
    private static final int NOTICE_TITLE_MAX_LENGTH = 50;
    private static final String DEPT_VEHICLE = "车源部";
    private static final String DEPT_FINANCE = "金融部";
    private static final String DEPT_AFTER_SALES = "售后部";
    private static final String DEPT_ACCOUNTING = "财务部";

    private final ISysNoticeService sysNoticeService;
    private final SysBusinessNoticeMapper sysBusinessNoticeMapper;

    /**
     * 同步一条业务事件到后台通知中心。
     *
     * <p>必须同时存在业务场景、稳定的业务单号和渲染后的通知文案；缺少任一项时无法安全地
     * 去重或展示，直接跳过，不能用收件人编号代替业务单号而把同一事件拆成多条后台消息。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void publish(String sceneCode, String outId, String title, String content)
    {
        List<String> departmentNames = resolveDepartmentNames(sceneCode);
        if (departmentNames == null)
        {
            return;
        }
        publishToDepartments(sceneCode, outId, departmentNames, title, content);
    }

    /**
     * 将一条业务通知发送给调用方明确指定的后台部门。
     *
     * <p>订单编排需要根据当前可办理任务选择金融、保险、牌证、车源或财务部门，无法仅通过
     * 粗粒度场景编码静态推断。显式部门列表为空时直接跳过，防止范围记录缺失后退化成全员公告。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void publishToDepartments(String sceneCode, String outId, List<String> departmentNames,
                                     String title, String content)
    {
        // 迁移脚本可以独立于应用发布执行。表未就绪时只禁用后台镜像，不能阻断 App
        // 已有的短信、微信或站内消息分发；下一次调用会重新检测，迁移后无需重启即可启用。
        if (sysBusinessNoticeMapper.selectBusinessNoticeTableCount() < 2)
        {
            log.warn("后台业务通知迁移表尚未完成，跳过场景 {} 的若依公告镜像", sceneCode);
            return;
        }
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId)
            || StringUtils.isEmpty(title) || StringUtils.isEmpty(content) || departmentNames == null)
        {
            return;
        }
        List<String> normalizedDepartmentNames = departmentNames.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .distinct()
            .toList();
        if (normalizedDepartmentNames.isEmpty())
        {
            return;
        }

        // 唯一键先占位再创建公告；并发分发时只有抢到占位的一方会插入 sys_notice。
        if (sysBusinessNoticeMapper.claimBusinessEvent(sceneCode, outId) == 0)
        {
            return;
        }

        SysNotice notice = new SysNotice();
        notice.setNoticeTitle(StringUtils.substring(title.trim(), 0, NOTICE_TITLE_MAX_LENGTH));
        notice.setNoticeContent(toSafeNoticeContent(content));
        notice.setNoticeType("1");
        notice.setStatus("0");
        notice.setCreateBy("system");
        if (sysNoticeService.insertNotice(notice) != 1 || notice.getNoticeId() == null)
        {
            throw new ServiceException("创建后台业务通知失败");
        }
        if (sysBusinessNoticeMapper.bindBusinessEventNotice(sceneCode, outId, notice.getNoticeId()) != 1)
        {
            throw new ServiceException("绑定后台业务通知失败");
        }

        int boundDepartments = sysBusinessNoticeMapper.insertNoticeDepartments(
            notice.getNoticeId(), normalizedDepartmentNames);
        if (boundDepartments != normalizedDepartmentNames.size())
        {
            // 部门缺失时整体回滚，防止一条本应定向的业务通知因范围为空而退化成全员可见。
            throw new ServiceException("后台业务通知部门范围配置不完整");
        }
    }

    /**
     * 返回场景对应的后台处理部门。未登记的场景返回 null，宁可暂不通知，也不能意外向全员泄露业务信息。
     * 金融部处理贷款资料和审批，财务部处理订单收款、佣金、业绩和权益结算，因此两者不能混用。
     */
    private List<String> resolveDepartmentNames(String sceneCode)
    {
        return switch (sceneCode)
        {
            case "order" -> List.of(DEPT_VEHICLE, DEPT_ACCOUNTING);
            case "lead" -> List.of(DEPT_FINANCE);
            case "after_sale", "insurance_renewal" -> List.of(DEPT_AFTER_SALES);
            case "commission", "withdrawal", "performance", "benefit" -> List.of(DEPT_ACCOUNTING);
            default -> null;
        };
    }

    /**
     * 后台详情页沿用若依公告的富文本渲染方式，而业务模板参数中包含客户姓名、车型、工单标题等外部输入。
     * 业务通知只按纯文本展示，先转义 HTML 再保留换行，避免任意模板参数通过 v-html 进入后台页面。
     */
    private String toSafeNoticeContent(String content)
    {
        return HtmlUtils.htmlEscape(content).replace("\r\n", "\n").replace("\n", "<br/>");
    }
}
