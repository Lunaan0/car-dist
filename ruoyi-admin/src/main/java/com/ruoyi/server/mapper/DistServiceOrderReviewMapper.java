package com.ruoyi.server.mapper;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.vo.DistServiceOrderReviewPageVO;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;

/**
 * Read model for reviews stored directly on service-order rows.
 *
 * <p>Maintenance IDs are returned as positive values and rescue IDs as negative
 * values. This keeps the existing single detail URL unambiguous even though the
 * two order tables have separate auto-increment ID sequences.</p>
 */
public interface DistServiceOrderReviewMapper {

    IPage<DistServiceOrderReviewPageVO> selectManagePage(Page<DistServiceOrderReviewPageVO> page,
                                                         @Param("orderType") String orderType,
                                                         @Param("orderNo") String orderNo,
                                                         @Param("score") Integer score,
                                                         @Param("keyword") String keyword,
                                                         @Param("adminReviewDeleted") String adminReviewDeleted,
                                                         @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);

    DistServiceOrderReviewPageVO selectManageDetail(@Param("id") Long id,
                                                     @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);
}
