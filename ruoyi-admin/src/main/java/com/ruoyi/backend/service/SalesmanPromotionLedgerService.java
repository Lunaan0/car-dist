package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.SalesmanPromotionLedgerQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanPromotionLedgerVO;
import com.ruoyi.backend.mapper.SalesmanPromotionLedgerMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 业务员拓客成交台账服务，只读取已归因到本人的成交线索和订单。 */
@Service
@RequiredArgsConstructor
public class SalesmanPromotionLedgerService {

    private final SalesmanPromotionLedgerMapper ledgerMapper;
    private final SalesmanStoreAccessService salesmanStoreAccessService;

    public SalesmanPromotionLedgerVO page(Long salesmanId, SalesmanPromotionLedgerQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        SalesmanPromotionLedgerQueryDTO query = queryDTO == null
            ? new SalesmanPromotionLedgerQueryDTO() : queryDTO;
        QueryWindow window = queryWindow(query);
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 20, 100);
        String carModelName = StringUtils.trimToNull(query.getCarModelName());

        SalesmanPromotionLedgerVO result = ledgerMapper.selectSummary(
            salesmanId, window.startTime, window.endTimeExclusive, carModelName);
        if (result == null) {
            result = new SalesmanPromotionLedgerVO();
        }
        long total = ledgerMapper.countRecords(salesmanId, window.startTime, window.endTimeExclusive, carModelName);
        result.setTotal(total);
        result.setCurrent(pageNum);
        result.setSize(pageSize);
        result.setPages(total == 0 ? 0 : (total + pageSize - 1) / pageSize);
        result.setCarModelOptions(ledgerMapper.selectCarModelOptions(
            salesmanId, window.startTime, window.endTimeExclusive));
        long offset = (long) (pageNum - 1) * pageSize;
        result.setRecords(offset >= total ? java.util.List.of() : ledgerMapper.selectPage(
            salesmanId, window.startTime, window.endTimeExclusive, carModelName, offset, pageSize));
        return result;
    }

    public SalesmanPromotionLedgerVO.Detail detail(Long salesmanId, Long orderId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        if (orderId == null) {
            throw new ServiceException("成交订单 ID 不能为空");
        }
        SalesmanPromotionLedgerVO.Record record = ledgerMapper.selectRecordByOrderId(salesmanId, orderId);
        if (record == null) {
            throw new ServiceException("成交记录不存在或不属于当前业务员");
        }
        SalesmanPromotionLedgerVO.Detail detail = new SalesmanPromotionLedgerVO.Detail();
        detail.setRecord(record);
        detail.setFollowLogs(ledgerMapper.selectFollowLogs(salesmanId, record.getLeadId()));
        return detail;
    }

    /** 兼容旧客户端按线索 ID 打开台账详情，返回该线索最近一笔订单。 */
    public SalesmanPromotionLedgerVO.Detail detailByLeadId(Long salesmanId, Long leadId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        if (leadId == null) {
            throw new ServiceException("成交线索 ID 不能为空");
        }
        SalesmanPromotionLedgerVO.Record record = ledgerMapper.selectLatestRecordByLeadId(salesmanId, leadId);
        if (record == null) {
            throw new ServiceException("成交记录不存在或不属于当前业务员");
        }
        SalesmanPromotionLedgerVO.Detail detail = new SalesmanPromotionLedgerVO.Detail();
        detail.setRecord(record);
        detail.setFollowLogs(ledgerMapper.selectFollowLogs(salesmanId, leadId));
        return detail;
    }

    private QueryWindow queryWindow(SalesmanPromotionLedgerQueryDTO query) {
        LocalDate startDate = query.getStartDate();
        LocalDate endDate = query.getEndDate();
        if ((startDate == null) != (endDate == null)) {
            throw new ServiceException("成交开始日期和结束日期必须同时传入");
        }
        if (startDate != null && startDate.isAfter(endDate)) {
            throw new ServiceException("成交开始日期不能晚于结束日期");
        }
        return startDate == null ? new QueryWindow(null, null)
            : new QueryWindow(startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay());
    }

    private record QueryWindow(LocalDateTime startTime, LocalDateTime endTimeExclusive) {
    }
}
