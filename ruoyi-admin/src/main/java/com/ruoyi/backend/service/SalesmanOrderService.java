package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.SalesmanOrderQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanAccessoryOrderProgressDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryOrderAssignDTO;
import com.ruoyi.backend.entity.vo.SalesmanAccessoryOrderVO;
import com.ruoyi.backend.entity.vo.SalesmanCarOrderDetailVO;
import com.ruoyi.backend.entity.vo.SalesmanCarOrderVO;

/** 业务员端门店订单查询服务。 */
public interface SalesmanOrderService {
    IPage<SalesmanCarOrderVO> listCarOrders(Long salesmanId, SalesmanOrderQueryDTO queryDTO);
    SalesmanCarOrderDetailVO getCarOrderDetail(Long salesmanId, Long orderId);
    IPage<SalesmanAccessoryOrderVO> listAccessoryOrders(Long salesmanId, SalesmanOrderQueryDTO queryDTO);
    SalesmanAccessoryOrderVO getAccessoryOrderDetail(Long salesmanId, Long orderId);
    void recordAccessoryOrderProgress(Long salesmanId, Long orderId, SalesmanAccessoryOrderProgressDTO progressDTO);

    /** 门店端查询当前门店全部购车订单，不按业务员个人归属过滤。 */
    IPage<SalesmanCarOrderVO> listCarOrdersForStore(Long storeUserId, SalesmanOrderQueryDTO queryDTO);

    /** 门店端查看当前门店购车订单详情。 */
    SalesmanCarOrderDetailVO getCarOrderDetailForStore(Long storeUserId, Long orderId);

    /** 门店端查询当前门店全部配件订单，不按业务员个人归属过滤。 */
    IPage<SalesmanAccessoryOrderVO> listAccessoryOrdersForStore(Long storeUserId, SalesmanOrderQueryDTO queryDTO);

    /** 门店端查看当前门店配件订单详情。 */
    SalesmanAccessoryOrderVO getAccessoryOrderDetailForStore(Long storeUserId, Long orderId);

    /** 门店端仅为尚未归属业务员的配件订单指定负责人。 */
    void assignUnassignedAccessoryOrderForStore(Long storeUserId, Long orderId,
                                                 StoreAccessoryOrderAssignDTO assignDTO);

}
