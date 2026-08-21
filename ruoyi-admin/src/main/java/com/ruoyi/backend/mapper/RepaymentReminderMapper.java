package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.dto.RepaymentReminderQueryDTO;
import com.ruoyi.backend.entity.vo.RepaymentNotificationLogVO;
import com.ruoyi.backend.entity.vo.RepaymentReminderVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/** 金融部人工还款提醒的跨表只读查询。 */
public interface RepaymentReminderMapper {
    IPage<RepaymentReminderVO> selectPage(Page<RepaymentReminderVO> page,
                                           @Param("query") RepaymentReminderQueryDTO query,
                                           @Param("scopeType") String scopeType,
                                           @Param("scopeUserId") Long scopeUserId,
                                           @Param("handlerIds") List<Long> handlerIds);

    /** 查询某笔金融档案下的全部期次，供工作台展开后逐期人工处理。 */
    List<RepaymentReminderVO> selectOrderPeriods(@Param("financeCaseId") Long financeCaseId,
                                                  @Param("scopeType") String scopeType,
                                                  @Param("scopeUserId") Long scopeUserId,
                                                  @Param("handlerIds") List<Long> handlerIds);

    RepaymentReminderVO selectByRecordId(@Param("recordId") Long recordId,
                                         @Param("scopeType") String scopeType,
                                         @Param("scopeUserId") Long scopeUserId,
                                         @Param("handlerIds") List<Long> handlerIds);

    List<RepaymentNotificationLogVO> selectNotificationLogs(@Param("recordId") Long recordId);

    String selectManualActionType(@Param("recordId") Long recordId,
                                  @Param("requestId") String requestId);

    int insertManualAction(@Param("recordId") Long recordId,
                           @Param("requestId") String requestId,
                           @Param("actionType") String actionType,
                           @Param("reason") String reason,
                           @Param("operatorUserId") Long operatorUserId,
                           @Param("resultStatus") String resultStatus,
                           @Param("createTime") LocalDateTime createTime);
}
