package com.ruoyi.backend.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 后台业务通知与若依公告体系的关联数据访问层。
 *
 * <p>业务场景、业务事件和若依公告 ID 分开存储，使业务通知可以复用 sys_notice 的
 * 已读能力，同时不改变已有人工公告的全员可见口径。</p>
 */
public interface SysBusinessNoticeMapper
{
    /**
     * 检查后台业务通知依赖的迁移表是否已全部存在。
     *
     * @return 已存在的依赖表数量
     */
    int selectBusinessNoticeTableCount();

    int claimBusinessEvent(@Param("sceneCode") String sceneCode, @Param("outId") String outId,
        @Param("eventCode") String eventCode, @Param("businessType") String businessType,
        @Param("aggregateType") String aggregateType, @Param("aggregateId") Long aggregateId,
        @Param("businessNo") String businessNo, @Param("storeId") Long storeId,
        @Param("priority") String priority, @Param("requiresAction") boolean requiresAction,
        @Param("redirectPath") String redirectPath, @Param("eventVersion") String eventVersion);

    int bindBusinessEventNotice(@Param("sceneCode") String sceneCode, @Param("outId") String outId,
        @Param("noticeId") Long noticeId);

    int insertNoticeDepartments(@Param("noticeId") Long noticeId, @Param("departmentNames") List<String> departmentNames);
}
