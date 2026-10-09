package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.entity.dto.MoneyCallbackQuery;
import com.ruoyi.server.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.*;
import java.util.Set;

/** 平台商户范围的运维视图；不返回租约 token、原文、账户或签名。 */
@Service
@RequiredArgsConstructor
public class MoneyCallbackOperationsService {
    private final MoneyGatewayProperties properties;
    private final MoneyCallbackEventMapper events;
    private final MoneyCallbackReceiptMapper receipts;

    public IPage<EventView> events(MoneyCallbackQuery input) {
        var q = normalize(input, false);
        if (!properties.isCallbackEnabled()) {
            // 回调关闭时监控页仍需展示“未启用”状态；返回空页可避免访问尚未启用的回调表。
            return new Page<>(q.getPageNum(), q.getPageSize(), 0);
        }
        var wrapper = new LambdaQueryWrapper<MoneyCallbackEvent>()
            .ge(MoneyCallbackEvent::getReceivedAt, q.getFrom()).le(MoneyCallbackEvent::getReceivedAt, q.getTo())
            .eq(q.getProvider()!=null, MoneyCallbackEvent::getProvider,q.getProvider())
            .eq(q.getNotificationKind()!=null,MoneyCallbackEvent::getNotificationKind,q.getNotificationKind())
            .eq(q.getChannelProfileId()!=null,MoneyCallbackEvent::getChannelProfileId,q.getChannelProfileId())
            .eq(q.getStatus()!=null,MoneyCallbackEvent::getProcessStatus,q.getStatus())
            .eq(q.getTargetNo()!=null,MoneyCallbackEvent::getTargetNo,q.getTargetNo())
            .eq(q.getEventId()!=null,MoneyCallbackEvent::getId,q.getEventId())
            .orderByDesc(MoneyCallbackEvent::getReceivedAt).orderByDesc(MoneyCallbackEvent::getId);
        return events.selectPage(new Page<MoneyCallbackEvent>(q.getPageNum(),q.getPageSize()),wrapper).convert(this::view);
    }
    public IPage<ReceiptView> receipts(MoneyCallbackQuery input) {
        var q = normalize(input,true);
        if (!properties.isCallbackEnabled()) {
            // 验签列表与事件列表采用相同的停用行为，不把安全开关显示成页面请求错误。
            return new Page<>(q.getPageNum(), q.getPageSize(), 0);
        }
        var wrapper = new LambdaQueryWrapper<MoneyCallbackReceipt>()
            .ge(MoneyCallbackReceipt::getReceivedAt,q.getFrom()).le(MoneyCallbackReceipt::getReceivedAt,q.getTo())
            .eq(q.getProvider()!=null,MoneyCallbackReceipt::getProvider,q.getProvider())
            .eq(q.getNotificationKind()!=null,MoneyCallbackReceipt::getNotificationKind,q.getNotificationKind())
            .eq(q.getChannelProfileId()!=null,MoneyCallbackReceipt::getChannelProfileId,q.getChannelProfileId())
            .eq(q.getStatus()!=null,MoneyCallbackReceipt::getVerificationStatus,q.getStatus())
            .eq(q.getEventId()!=null,MoneyCallbackReceipt::getEventId,q.getEventId())
            .orderByDesc(MoneyCallbackReceipt::getReceivedAt).orderByDesc(MoneyCallbackReceipt::getId);
        return receipts.selectPage(new Page<MoneyCallbackReceipt>(q.getPageNum(),q.getPageSize()),wrapper)
            .convert(r -> new ReceiptView(r.getId(),r.getProvider(),r.getNotificationKind(),r.getChannelProfileId(),r.getVerificationStatus(),r.getResultCode(),r.getEventId(),r.getInputBytes(),r.getReceivedAt()));
    }
    public Summary summary() {
        LocalDateTime now=LocalDateTime.now();
        if (!properties.isCallbackEnabled()) return new Summary(false,now,null,null,null,null,null);
        long unresolved=events.selectCount(new LambdaQueryWrapper<MoneyCallbackEvent>().in(MoneyCallbackEvent::getProcessStatus,"PENDING","RETRY","PROCESSING"));
        long retries=events.selectCount(new LambdaQueryWrapper<MoneyCallbackEvent>().eq(MoneyCallbackEvent::getProcessStatus,"RETRY"));
        long expired=events.selectCount(new LambdaQueryWrapper<MoneyCallbackEvent>().eq(MoneyCallbackEvent::getProcessStatus,"PROCESSING").le(MoneyCallbackEvent::getLeaseUntil,now));
        long overdue=events.selectCount(new LambdaQueryWrapper<MoneyCallbackEvent>().in(MoneyCallbackEvent::getProcessStatus,"PENDING","RETRY","PROCESSING")
            .le(MoneyCallbackEvent::getReceivedAt,now.minusMinutes(15)));
        long rejected=receipts.selectCount(new LambdaQueryWrapper<MoneyCallbackReceipt>().eq(MoneyCallbackReceipt::getVerificationStatus,"REJECTED")
            .ge(MoneyCallbackReceipt::getReceivedAt,now.minusMinutes(15)));
        return new Summary(true,now,unresolved,retries,expired,overdue,rejected);
    }
    /** 只重新排队原事件；不执行外部请求，不更改尝试计数或任何资金状态。 */
    @Transactional(propagation=Propagation.REQUIRES_NEW,rollbackFor=Exception.class)
    public void requeue(Long id) {
        requireEnabled(); if(id==null || id<=0) throw new ServiceException("事件编号无效");
        MoneyCallbackEvent event=events.lockById(id); LocalDateTime now=LocalDateTime.now();
        if(event==null || !Set.of("RETRY","PROCESSING").contains(String.valueOf(event.getProcessStatus()))) throw new ServiceException("该事件无需重新排队");
        if(event.getLeaseUntil()!=null && event.getLeaseUntil().isAfter(now)) throw new ServiceException("事件正在处理，请稍后刷新");
        if("OPERATOR_REQUEUED".equals(event.getResultCode()) && event.getNextAttemptAt()!=null && event.getNextAttemptAt().isAfter(now)) throw new ServiceException("已重新排队，请等待后台处理");
        if(events.update(null,new LambdaUpdateWrapper<MoneyCallbackEvent>().eq(MoneyCallbackEvent::getId,id)
            .eq(MoneyCallbackEvent::getProcessStatus,event.getProcessStatus()).set(MoneyCallbackEvent::getProcessStatus,"RETRY")
            .set(MoneyCallbackEvent::getNextAttemptAt,now.plusSeconds(5)).set(MoneyCallbackEvent::getLeaseToken,null)
            .set(MoneyCallbackEvent::getLeaseUntil,null).set(MoneyCallbackEvent::getResultCode,"OPERATOR_REQUEUED"))!=1) throw new ServiceException("事件已变化，请刷新");
    }
    private EventView view(MoneyCallbackEvent e) {
        boolean busy=e.getLeaseUntil()!=null && e.getLeaseUntil().isAfter(LocalDateTime.now());
        return new EventView(e.getId(),e.getProvider(),e.getNotificationKind(),e.getChannelProfileId(),e.getTargetId(),e.getTargetNo(),e.getEventType(),
            e.getProcessStatus(),e.getDeliveryCount(),e.getAttemptCount(),e.getResultCode(),e.getReceivedAt(),e.getLastReceivedAt(),e.getNextAttemptAt(),e.getLeaseUntil(),e.getProcessedAt(),
            !busy && Set.of("RETRY","PROCESSING").contains(String.valueOf(e.getProcessStatus()))
                && !("OPERATOR_REQUEUED".equals(e.getResultCode()) && e.getNextAttemptAt()!=null && e.getNextAttemptAt().isAfter(LocalDateTime.now())));
    }
    private void requireEnabled() { if(!properties.isCallbackEnabled()) throw new ServiceException("资金回调处理未启用，先核对迁移与配置"); }
    private MoneyCallbackQuery normalize(MoneyCallbackQuery input,boolean receipt) {
        MoneyCallbackQuery q=input==null ? new MoneyCallbackQuery():input;
        int page=q.getPageNum()==null?1:q.getPageNum(),size=q.getPageSize()==null?20:q.getPageSize();
        if(page<1 || page>10000 || size<1 || size>100) throw new ServiceException("分页范围无效");
        if(q.getProvider()!=null && !Set.of("ALIPAY","WECHAT").contains(q.getProvider())) throw new ServiceException("渠道无效");
        if(q.getNotificationKind()!=null && !Set.of("PAYMENT","REFUND","PAYOUT").contains(q.getNotificationKind())) throw new ServiceException("通知类型无效");
        if(q.getStatus()!=null && !(receipt?Set.of("NOT_VERIFIED","VERIFIED","REJECTED"):Set.of("PENDING","RETRY","PROCESSING","PROCESSED")).contains(q.getStatus())) throw new ServiceException("状态无效");
        if(q.getChannelProfileId()!=null && !q.getChannelProfileId().matches("[A-Za-z0-9_-]{1,64}")) throw new ServiceException("配置版本无效");
        if(q.getTargetNo()!=null && (receipt || !q.getTargetNo().matches("[A-Za-z0-9_-]{1,64}"))) throw new ServiceException("原单查询参数无效");
        if(q.getEventId()!=null && q.getEventId()<=0) throw new ServiceException("事件编号无效");
        LocalDateTime to=q.getTo()==null?LocalDateTime.now():q.getTo(); LocalDateTime from=q.getFrom()==null?to.minusDays(7):q.getFrom();
        if(from.isAfter(to) || Duration.between(from,to).compareTo(Duration.ofDays(31))>0) throw new ServiceException("查询时间范围需在31天以内");
        q.setPageNum(page);q.setPageSize(size);q.setFrom(from);q.setTo(to);return q;
    }
    public record EventView(Long id,String provider,String notificationKind,String profileId,Long targetId,String targetNo,String eventType,
        String status,Long deliveries,Integer attempts,String resultCode,LocalDateTime receivedAt,LocalDateTime lastReceivedAt,LocalDateTime nextAttemptAt,
        LocalDateTime leaseUntil,LocalDateTime processedAt,boolean canRequeue) {}
    public record ReceiptView(Long id,String provider,String notificationKind,String profileId,String status,String resultCode,Long eventId,Long bytes,LocalDateTime receivedAt) {}
    public record Summary(boolean enabled,LocalDateTime generatedAt,Long unresolved,Long retries,Long expiredLeases,Long overdue,Long rejectedRecent) {}
}
