package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.vo.SysBusinessNoticeVO;
import com.ruoyi.backend.entity.vo.SysBusinessNoticeAssigneeVO;
import com.ruoyi.backend.entity.vo.SysBusinessNoticeDeptOptionVO;
import com.ruoyi.backend.entity.vo.SysBusinessNoticeRoleOptionVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysBusinessNoticeRecipientMapper {
    int insertRecipients(@Param("noticeId") Long noticeId, @Param("roleKeys") List<String> roleKeys,
                         @Param("includeAdmin") boolean includeAdmin,
                         @Param("dueTime") java.time.LocalDateTime dueTime,
                         @Param("roleTitles") java.util.Map<String, String> roleTitles,
                         @Param("roleContents") java.util.Map<String, String> roleContents,
                         @Param("initialProcessStatus") String initialProcessStatus);

    long countVisible(@Param("userId") Long userId, @Param("sceneCode") String sceneCode,
                      @Param("businessType") String businessType, @Param("deptId") Long deptId,
                      @Param("unassignedDept") Boolean unassignedDept,
                      @Param("roleKey") String roleKey, @Param("storeId") Long storeId,
                      @Param("priority") String priority, @Param("requiresAction") Boolean requiresAction,
                      @Param("readStatus") String readStatus, @Param("processStatus") String processStatus,
                      @Param("overdue") Boolean overdue, @Param("startTime") java.time.LocalDateTime startTime,
                      @Param("endTime") java.time.LocalDateTime endTime);

    List<SysBusinessNoticeVO> selectPage(@Param("userId") Long userId, @Param("sceneCode") String sceneCode,
                                         @Param("businessType") String businessType, @Param("deptId") Long deptId,
                                         @Param("unassignedDept") Boolean unassignedDept,
                                         @Param("roleKey") String roleKey, @Param("storeId") Long storeId,
                                         @Param("priority") String priority, @Param("requiresAction") Boolean requiresAction,
                                         @Param("readStatus") String readStatus, @Param("processStatus") String processStatus,
                                         @Param("overdue") Boolean overdue, @Param("startTime") java.time.LocalDateTime startTime,
                                         @Param("endTime") java.time.LocalDateTime endTime,
                                          @Param("offset") long offset, @Param("pageSize") int pageSize);

    List<SysBusinessNoticeRoleOptionVO> selectEnabledRoleOptions();

    List<SysBusinessNoticeDeptOptionVO> selectEnabledDeptOptions();

    SysBusinessNoticeVO selectDetail(@Param("userId") Long userId, @Param("recipientId") Long recipientId);

    long countUnread(@Param("userId") Long userId);
    long countPending(@Param("userId") Long userId);
    long countOverdue(@Param("userId") Long userId);
    int markRead(@Param("userId") Long userId, @Param("recipientId") Long recipientId);
    int markAllRead(@Param("userId") Long userId);
    int process(@Param("userId") Long userId, @Param("recipientId") Long recipientId,
                @Param("processStatus") String processStatus, @Param("remark") String remark);
    int processByBusinessEvent(@Param("userId") Long userId, @Param("sceneCode") String sceneCode,
                               @Param("outId") String outId, @Param("processStatus") String processStatus,
                               @Param("remark") String remark);
    int processByBusinessEventPrefix(@Param("userId") Long userId, @Param("sceneCode") String sceneCode,
                                     @Param("outIdPrefix") String outIdPrefix,
                                     @Param("processStatus") String processStatus, @Param("remark") String remark);
    int escalateOverdueManagerRecipients();

    int insertOverdueAdminEscalationRecipients();
    long countOwned(@Param("userId") Long userId, @Param("recipientId") Long recipientId);

    SysBusinessNoticeVO selectAssignmentSource(@Param("userId") Long userId, @Param("recipientId") Long recipientId);

    List<SysBusinessNoticeAssigneeVO> selectAssignees(@Param("userId") Long userId,
                                                      @Param("recipientId") Long recipientId);

    int countAssignee(@Param("noticeId") Long noticeId, @Param("deptId") Long deptId,
                      @Param("roleKey") String roleKey, @Param("assigneeUserId") Long assigneeUserId);

    int closeAssignableRecipients(@Param("noticeId") Long noticeId, @Param("deptId") Long deptId,
                                  @Param("roleKey") String roleKey, @Param("assigneeUserId") Long assigneeUserId,
                                  @Param("remark") String remark);

    int activateAssignee(@Param("noticeId") Long noticeId, @Param("deptId") Long deptId,
                         @Param("roleKey") String roleKey, @Param("assigneeUserId") Long assigneeUserId,
                         @Param("assignedBy") Long assignedBy, @Param("remark") String remark);

    int insertAssignmentLog(@Param("noticeId") Long noticeId, @Param("fromUserId") Long fromUserId,
                            @Param("toUserId") Long toUserId, @Param("assignedBy") Long assignedBy,
                            @Param("remark") String remark);
}
