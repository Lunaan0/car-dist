package com.ruoyi.system.service.impl;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.system.domain.SysNotice;
import com.ruoyi.system.domain.SysNoticeRead;
import com.ruoyi.system.mapper.SysNoticeReadMapper;
import com.ruoyi.system.service.ISysNoticeReadService;

/**
 * 公告已读记录 服务层实现
 *
 * @author ruoyi
 */
@Service
public class SysNoticeReadServiceImpl implements ISysNoticeReadService
{
    @Autowired
    private SysNoticeReadMapper noticeReadMapper;

    /**
     * 标记已读
     */
    @Override
    public void markRead(Long noticeId, Long userId)
    {
        SysNoticeRead record = new SysNoticeRead();
        record.setNoticeId(noticeId);
        record.setUserId(userId);
        if (hasDepartmentScopeTable())
        {
            noticeReadMapper.insertNoticeRead(record);
            return;
        }
        noticeReadMapper.insertNoticeReadWithoutDepartmentScope(record);
    }

    /**
     * 详情接口的范围校验与列表、已读写入使用同一 SQL 口径，避免用户绕过顶部铃铛直接访问通知编号。
     */
    @Override
    public boolean canReadNotice(Long noticeId, Long userId)
    {
        if (noticeId == null || userId == null)
        {
            return false;
        }
        return hasDepartmentScopeTable()
            ? noticeReadMapper.selectVisibleNoticeCount(noticeId, userId) > 0
            : noticeReadMapper.selectVisibleNoticeCountWithoutDepartmentScope(noticeId) > 0;
    }

    /**
     * 查询某用户未读公告数量
     */
    @Override
    public int selectUnreadCount(Long userId)
    {
        return hasDepartmentScopeTable()
            ? noticeReadMapper.selectUnreadCount(userId)
            : noticeReadMapper.selectUnreadCountWithoutDepartmentScope(userId);
    }

    /**
     * 查询公告列表并标记当前用户已读状态
     */
    @Override
    public List<SysNotice> selectNoticeListWithReadStatus(Long userId, int limit)
    {
        return hasDepartmentScopeTable()
            ? noticeReadMapper.selectNoticeListWithReadStatus(userId, limit)
            : noticeReadMapper.selectNoticeListWithReadStatusWithoutDepartmentScope(userId, limit);
    }

    /**
     * 批量标记已读
     */
    @Override
    public void markReadBatch(Long userId, Long[] noticeIds)
    {
        if (noticeIds == null || noticeIds.length == 0)
        {
            return;
        }
        if (hasDepartmentScopeTable())
        {
            noticeReadMapper.insertNoticeReadBatch(userId, noticeIds);
            return;
        }
        noticeReadMapper.insertNoticeReadBatchWithoutDepartmentScope(userId, noticeIds);
    }

    /**
     * 部门范围迁移可能在应用已启动后才由运维执行，因此不能在启动时缓存结果。
     * 每次通知操作前查询元数据，使同一实例无需重启即可从若依原生全员通知
     * 切换到按部门可见的业务通知；未迁移时也绝不引用不存在的表。
     */
    private boolean hasDepartmentScopeTable()
    {
        return noticeReadMapper.selectDepartmentScopeTableCount() > 0;
    }

    /**
     * 查询已阅读某公告的用户列表
     */
    @Override
    public List<Map<String, Object>> selectReadUsersByNoticeId(Long noticeId, String searchValue)
    {
        return noticeReadMapper.selectReadUsersByNoticeId(noticeId, searchValue);
    }

    /**
     * 删除公告时清理对应已读记录
     */
    @Override
    public void deleteByNoticeIds(Long[] noticeIds)
    {
        noticeReadMapper.deleteByNoticeIds(noticeIds);
    }
}
