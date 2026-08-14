package com.ruoyi.system.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.SysNotice;
import com.ruoyi.system.domain.SysNoticeRead;

/**
 * 公告已读记录 数据层
 *
 * @author ruoyi
 */
public interface SysNoticeReadMapper
{
    /**
     * 检查部门通知范围表是否已经完成迁移。
     *
     * @return 表存在数量
     */
    public int selectDepartmentScopeTableCount();

    /**
     * 新增已读记录（忽略重复）
     *
     * @param noticeRead 已读记录
     * @return 结果
     */
    public int insertNoticeRead(SysNoticeRead noticeRead);

    /**
     * 迁移前使用若依原生的全员通知已读写入逻辑。
     *
     * @param noticeRead 已读记录
     * @return 结果
     */
    public int insertNoticeReadWithoutDepartmentScope(SysNoticeRead noticeRead);

    /**
     * 查询某用户未读公告数量
     *
     * @param userId 用户ID
     * @return 未读数量
     */
    public int selectUnreadCount(@Param("userId") Long userId);

    /**
     * 查询未迁移部门范围表时的未读公告数量。
     *
     * @param userId 用户ID
     * @return 未读数量
     */
    public int selectUnreadCountWithoutDepartmentScope(@Param("userId") Long userId);

    /**
     * 查询某用户是否已读某公告
     *
     * @param noticeId 公告ID
     * @param userId   用户ID
     * @return 已读记录数（0未读 1已读）
     */
    public int selectIsRead(@Param("noticeId") Long noticeId, @Param("userId") Long userId);

    /**
     * 查询未迁移部门范围表时的已读状态。
     *
     * @param noticeId 公告ID
     * @param userId 用户ID
     * @return 已读记录数
     */
    public int selectIsReadWithoutDepartmentScope(@Param("noticeId") Long noticeId, @Param("userId") Long userId);

    /**
     * 校验用户是否可读取公告。部门业务通知必须在详情接口再次校验，不能只依赖顶部列表过滤。
     *
     * @param noticeId 公告ID
     * @param userId 用户ID
     * @return 可读取记录数
     */
    public int selectVisibleNoticeCount(@Param("noticeId") Long noticeId, @Param("userId") Long userId);

    /**
     * 校验未迁移部门范围表时的公告可读性。
     *
     * @param noticeId 公告ID
     * @return 可读取记录数
     */
    public int selectVisibleNoticeCountWithoutDepartmentScope(@Param("noticeId") Long noticeId);

    /**
     * 批量标记已读
     *
     * @param userId    用户ID
     * @param noticeIds 公告ID数组
     * @return 结果
     */
    public int insertNoticeReadBatch(@Param("userId") Long userId, @Param("noticeIds") Long[] noticeIds);

    /**
     * 迁移前按若依原生规则批量标记已读。
     *
     * @param userId 用户ID
     * @param noticeIds 公告ID数组
     * @return 结果
     */
    public int insertNoticeReadBatchWithoutDepartmentScope(@Param("userId") Long userId, @Param("noticeIds") Long[] noticeIds);

    /**
     * 查询带已读状态的公告列表（SQL层限制条数，一次查询完成）
     *
     * @param userId 用户ID
     * @param limit  最多返回条数
     * @return 带 isRead 标记的公告列表
     */
    public List<SysNotice> selectNoticeListWithReadStatus(@Param("userId") Long userId, @Param("limit") int limit);

    /**
     * 查询未迁移部门范围表时带已读状态的公告列表。
     *
     * @param userId 用户ID
     * @param limit 最大返回条数
     * @return 公告列表
     */
    public List<SysNotice> selectNoticeListWithReadStatusWithoutDepartmentScope(@Param("userId") Long userId, @Param("limit") int limit);

    /**
     * 查询已阅读某公告的用户列表
     *
     * @param noticeId 公告ID
     * @param searchValue 搜索值
     * @return 已读用户列表
     */
    public List<Map<String, Object>> selectReadUsersByNoticeId(@Param("noticeId") Long noticeId, @Param("searchValue") String searchValue);

    /**
     * 公告删除时清理对应已读记录
     *
     * @param noticeIds 公告ID数组
     * @return 结果
     */
    public int deleteByNoticeIds(@Param("noticeIds") Long[] noticeIds);
}
