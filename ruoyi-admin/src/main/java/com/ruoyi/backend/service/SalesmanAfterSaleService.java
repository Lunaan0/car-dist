package com.ruoyi.backend.service;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleCaseQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleFollowRecordCreateDTO;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleReminderQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleWorkOrderQueryDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleCaseDetailRaw;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleCaseEventVO;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleCustomerRaw;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleReminderRaw;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleRescueOrderVO;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleWorkOrderVO;
import com.ruoyi.backend.entity.vo.SalesmanCarOrderVO;
import com.ruoyi.backend.mapper.DistAfterSaleCaseEventMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.SalesmanAfterSaleMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;

/**
 * 业务员端客户售后跟进服务。
 *
 * <p>售后案件的处理人、履约技师和推广业务员可能不同。业务员端只允许读取其推广成交订单的车主案件，
 * 并只可追加客户沟通记录；不得借此接口接单、派单、改变履约进度或关闭案件。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanAfterSaleService {

    private static final String EVENT_TYPE_SALESMAN_FOLLOW = "salesman_follow";

    private final SalesmanAfterSaleMapper salesmanAfterSaleMapper;
    private final DistAfterSaleCaseEventMapper afterSaleCaseEventMapper;
    private final DistOrderMapper carOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final IDistUserService distUserService;
    private final SalesmanStoreAccessService salesmanStoreAccessService;

    /**
     * 查询当前业务员归属车主的全部售后履约工单。道路救援和上门维保在 SQL 中统一为一套状态口径，
     * 归属只使用车主业务员快照，避免因业务员调店或订单历史推广字段变化造成越权或漏单。
     */
    public IPage<SalesmanAfterSaleWorkOrderVO> listWorkOrders(Long salesmanId,
                                                               SalesmanAfterSaleWorkOrderQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        SalesmanAfterSaleWorkOrderQueryDTO query = queryDTO == null
            ? new SalesmanAfterSaleWorkOrderQueryDTO() : queryDTO;
        Page<SalesmanAfterSaleWorkOrderVO> page = new Page<>(
            PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 50));
        return salesmanAfterSaleMapper.selectWorkOrderPageBySalesman(page, salesmanId, query);
    }

    /** 查询单个工单详情，orderType 只允许 maintenance 或 rescue。 */
    public SalesmanAfterSaleWorkOrderVO getWorkOrder(Long salesmanId, String orderType, Long orderId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        if (!"maintenance".equals(orderType) && !"rescue".equals(orderType)) {
            throw new ServiceException("售后工单类型不正确");
        }
        SalesmanAfterSaleWorkOrderVO result = salesmanAfterSaleMapper
            .selectWorkOrderByIdForSalesman(salesmanId, orderType, orderId);
        if (result == null) {
            throw new ServiceException("售后工单不存在或不属于当前业务员的车主");
        }
        return result;
    }

    /** 查询当前业务员成交客户的原始售后案件记录。 */
    public IPage<SalesmanAfterSaleCaseVO> listCases(Long salesmanId, SalesmanAfterSaleCaseQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        SalesmanAfterSaleCaseQueryDTO query = queryDTO == null ? new SalesmanAfterSaleCaseQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 20, 100);
        long total = salesmanAfterSaleMapper.countCasesBySalesman(salesmanId, query);
        Page<SalesmanAfterSaleCaseVO> page = new Page<>(pageNum, pageSize, total);
        long offset = (long) (pageNum - 1) * pageSize;
        page.setRecords(offset >= total ? Collections.emptyList()
            : salesmanAfterSaleMapper.selectCasePageBySalesman(salesmanId, query, offset, pageSize));
        return page;
    }

    /**
     * 返回案件及其关联表的原始记录。
     *
     * <p>先通过成交订单推广归属检查案件，再按案件已经保存的来源单据类型读取执行工单，
     * 既不猜测来源，也不会将技师端的状态加工成业务员端展示状态。</p>
     */
    public SalesmanAfterSaleCaseDetailRaw getCaseDetail(Long salesmanId, Long caseId) {
        // 详情接口与列表、提醒接口必须使用同一账号有效性边界，防止已离职或失去门店归属的账号继续读取历史客户数据。
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        DistAfterSaleCase afterSaleCase = requireCaseForSalesman(salesmanId, caseId);
        SalesmanAfterSaleCaseDetailRaw result = new SalesmanAfterSaleCaseDetailRaw();
        result.setAfterSaleCase(toAfterSaleCaseVO(afterSaleCase));
        result.setAfterSaleCaseEvents(afterSaleCaseEventMapper.selectList(
            new LambdaQueryWrapper<DistAfterSaleCaseEvent>()
                .eq(DistAfterSaleCaseEvent::getCaseId, caseId)
                .eq(DistAfterSaleCaseEvent::getOperatorUserId, salesmanId)
                .eq(DistAfterSaleCaseEvent::getEventType, EVENT_TYPE_SALESMAN_FOLLOW)
                .orderByDesc(DistAfterSaleCaseEvent::getId)).stream()
            .map(this::toAfterSaleCaseEventVO).toList());

        CarOrder carOrder = afterSaleCase.getCarOrderId() == null ? null : carOrderMapper.selectById(afterSaleCase.getCarOrderId());
        result.setCarOrder(toSalesmanCarOrderVO(carOrder));
        Long customerId = carOrder == null ? afterSaleCase.getUserId()
            : (carOrder.getCustomerUserId() == null ? carOrder.getUserId() : carOrder.getCustomerUserId());
        result.setCustomer(toCustomerRaw(customerId == null ? null : distUserService.getById(customerId)));

        if ("maintenance".equalsIgnoreCase(afterSaleCase.getSourceOrderType()) && afterSaleCase.getSourceOrderId() != null) {
            DistMaintenanceOrder maintenanceOrder = maintenanceOrderMapper.selectById(afterSaleCase.getSourceOrderId());
            assertFulfillmentOrderCustomer(afterSaleCase, customerId, maintenanceOrder == null ? null : maintenanceOrder.getUserId());
            result.setMaintenanceOrder(toMaintenanceOrderVO(maintenanceOrder));
        }
        if ("rescue".equalsIgnoreCase(afterSaleCase.getSourceOrderType()) && afterSaleCase.getSourceOrderId() != null) {
            DistRescueOrder rescueOrder = rescueOrderMapper.selectById(afterSaleCase.getSourceOrderId());
            assertFulfillmentOrderCustomer(afterSaleCase, customerId, rescueOrder == null ? null : rescueOrder.getUserId());
            result.setRescueOrder(toRescueOrderVO(rescueOrder));
        }
        return result;
    }

    /**
     * 为当前业务员的客户案件追加跟进事件。
     *
     * <p>只新增一行不可覆盖的事件日志，案件状态和关联履约工单状态都不在此方法中写入，
     * 防止客户沟通动作被误用为技师完工或后台关单动作。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createFollowRecord(Long salesmanId, Long caseId, SalesmanAfterSaleFollowRecordCreateDTO createDTO) {
        DistUser salesman = salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        requireCaseForSalesman(salesmanId, caseId);
        DistAfterSaleCaseEvent event = new DistAfterSaleCaseEvent();
        event.setCaseId(caseId);
        event.setOperatorUserId(salesmanId);
        event.setEventType(EVENT_TYPE_SALESMAN_FOLLOW);
        event.setFollowMethod(trimToNull(createDTO.getFollowMethod()));
        event.setEventContent(createDTO.getEventContent().trim());
        event.setOperatorName(resolveUserName(salesman));
        event.setCreateBy(salesman.getUsername());
        afterSaleCaseEventMapper.insert(event);
        return event.getId();
    }

    /**
     * 返回三个提醒来源的原始表记录。
     *
     * <p>金融首期还款日、保单到期日和售后 SLA 时间均保留为各表原值；接口不生成后续期次、
     * 不计算剩余天数，也不将不同表记录合成为统一展示卡片。</p>
     */
    public SalesmanAfterSaleReminderRaw listReminderSources(Long salesmanId, SalesmanAfterSaleReminderQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        SalesmanAfterSaleReminderQueryDTO query = queryDTO == null ? new SalesmanAfterSaleReminderQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 20, 100);
        long offset = (long) (pageNum - 1) * pageSize;
        SalesmanAfterSaleReminderRaw result = new SalesmanAfterSaleReminderRaw();
        result.setFinanceCases(rawPage(pageNum, pageSize, salesmanAfterSaleMapper.countFinanceCasesBySalesman(salesmanId),
            offset, salesmanAfterSaleMapper.selectFinanceCasePageBySalesman(salesmanId, offset, pageSize)));
        result.setInsurancePolicies(rawPage(pageNum, pageSize, salesmanAfterSaleMapper.countInsurancePoliciesBySalesman(salesmanId),
            offset, salesmanAfterSaleMapper.selectInsurancePolicyPageBySalesman(salesmanId, offset, pageSize)));
        result.setAfterSaleCases(rawPage(pageNum, pageSize, salesmanAfterSaleMapper.countAfterSaleCasesBySalesman(salesmanId),
            offset, salesmanAfterSaleMapper.selectAfterSaleCasePageBySalesman(salesmanId, offset, pageSize)));
        return result;
    }

    private DistAfterSaleCase requireCaseForSalesman(Long salesmanId, Long caseId) {
        if (caseId == null) {
            throw new ServiceException("售后案件不能为空");
        }
        DistAfterSaleCase afterSaleCase = salesmanAfterSaleMapper.selectCaseByIdForSalesman(salesmanId, caseId);
        if (afterSaleCase == null) {
            throw new ServiceException("售后案件不存在或不属于当前业务员的成交客户");
        }
        return afterSaleCase;
    }

    private String resolveUserName(DistUser user) {
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /**
     * 售后案件关联的履约单必须属于同一客户，否则来源单号可能被错误写入并泄露其他客户的地址、电话或定位。
     * 不存在来源单时保留历史案件的可读性；只有查到来源单且归属不一致时才拒绝详情响应。
     */
    private void assertFulfillmentOrderCustomer(DistAfterSaleCase afterSaleCase, Long orderCustomerId,
                                                Long fulfillmentCustomerId) {
        Long caseCustomerId = afterSaleCase.getUserId() == null ? orderCustomerId : afterSaleCase.getUserId();
        if (fulfillmentCustomerId != null && caseCustomerId != null && !fulfillmentCustomerId.equals(caseCustomerId)) {
            throw new ServiceException("售后案件关联的履约单不属于当前客户");
        }
    }

    /**
     * 仅复制客户表中可供业务员售后跟进使用的原始业务列，不格式化任何值。
     * 身份证号、登录凭证和推广归属字段属于客户隐私或渠道内部数据，不能随案件详情返回。
     */
    private SalesmanAfterSaleCustomerRaw toCustomerRaw(DistUser customer) {
        if (customer == null) {
            return null;
        }
        SalesmanAfterSaleCustomerRaw result = new SalesmanAfterSaleCustomerRaw();
        result.setId(customer.getId());
        result.setUsername(customer.getUsername());
        result.setRealName(customer.getRealName());
        result.setPhone(customer.getPhone());
        result.setAvatar(customer.getAvatar());
        return result;
    }

    /**
     * 将案件实体转换为业务员端白名单响应。详情查询仍需读取实体以校验客户和来源单归属，
     * 因此在服务边界完成转换，禁止实体随聚合对象直接序列化。
     */
    private SalesmanAfterSaleCaseVO toAfterSaleCaseVO(DistAfterSaleCase afterSaleCase) {
        if (afterSaleCase == null) {
            return null;
        }
        SalesmanAfterSaleCaseVO result = new SalesmanAfterSaleCaseVO();
        result.setId(afterSaleCase.getId());
        result.setCaseNo(afterSaleCase.getCaseNo());
        result.setCaseType(afterSaleCase.getCaseType());
        result.setSourceOrderType(afterSaleCase.getSourceOrderType());
        result.setTitle(afterSaleCase.getTitle());
        result.setContent(afterSaleCase.getContent());
        result.setPriority(afterSaleCase.getPriority());
        result.setCaseStatus(afterSaleCase.getCaseStatus());
        result.setSlaDueTime(afterSaleCase.getSlaDueTime());
        result.setClosedTime(afterSaleCase.getClosedTime());
        result.setCreateTime(afterSaleCase.getCreateTime());
        result.setUpdateTime(afterSaleCase.getUpdateTime());
        return result;
    }

    private SalesmanAfterSaleCaseEventVO toAfterSaleCaseEventVO(DistAfterSaleCaseEvent event) {
        SalesmanAfterSaleCaseEventVO result = new SalesmanAfterSaleCaseEventVO();
        result.setId(event.getId());
        result.setEventType(event.getEventType());
        result.setFollowMethod(event.getFollowMethod());
        result.setEventContent(event.getEventContent());
        result.setOperatorName(event.getOperatorName());
        result.setCreateTime(event.getCreateTime());
        return result;
    }

    private SalesmanCarOrderVO toSalesmanCarOrderVO(CarOrder order) {
        if (order == null) {
            return null;
        }
        return SalesmanCarOrderVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .orderStatus(order.getOrderStatus())
            .totalAmount(order.getTotalAmount())
            .createTime(order.getCreateTime())
            .orderPaidTime(order.getOrderPaidTime())
            .deliveredTime(order.getDeliveredTime())
            .paymentType(order.getPaymentType())
            .build();
    }

    private AppMaintenanceVO.OrderListItemVO toMaintenanceOrderVO(DistMaintenanceOrder order) {
        if (order == null) {
            return null;
        }
        return AppMaintenanceVO.OrderListItemVO.builder()
            .id(order.getId())
            .orderNo(order.getOrderNo())
            .appointmentDate(order.getAppointmentDate())
            .appointmentTime(order.getAppointmentTime())
            .estimatedDuration(order.getEstimatedDuration())
            .serviceFee(order.getServiceFee())
            .totalAmount(order.getTotalAmount())
            .orderStatus(order.getOrderStatus())
            .payStatus(order.getPayStatus())
            .reviewed("1".equals(order.getReviewed()))
            .build();
    }

    private SalesmanAfterSaleRescueOrderVO toRescueOrderVO(DistRescueOrder order) {
        if (order == null) {
            return null;
        }
        SalesmanAfterSaleRescueOrderVO result = new SalesmanAfterSaleRescueOrderVO();
        result.setId(order.getId());
        result.setOrderNo(order.getOrderNo());
        result.setServiceName(order.getServiceName());
        result.setFaultDesc(order.getFaultDesc());
        result.setEstimatedArrivalMin(order.getEstimatedArrivalMin());
        result.setTotalAmount(order.getTotalAmount());
        result.setOrderStatus(order.getOrderStatus());
        result.setPayStatus(order.getPayStatus());
        result.setPayWay(order.getPayWay());
        result.setPaidTime(order.getPaidTime());
        result.setCancelReason(order.getCancelReason());
        result.setFinishTime(order.getFinishTime());
        return result;
    }

    private <T> IPage<T> rawPage(int pageNum, int pageSize, long total, long offset, List<T> records) {
        Page<T> result = new Page<>(pageNum, pageSize, total);
        result.setRecords(offset >= total ? Collections.emptyList() : records);
        return result;
    }
}
