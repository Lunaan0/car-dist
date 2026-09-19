package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistMarketingManagerApplication;
import com.ruoyi.server.entity.dto.MarketingManagerApplicationQueryDTO;
import com.ruoyi.server.entity.vo.MarketingManagerApplicationVO;
import com.ruoyi.server.entity.vo.MarketingManagerRosterVO;
import org.apache.ibatis.annotations.Param;

/** 营销主管历史申请和主管名册查询。 */
public interface DistMarketingManagerApplicationMapper extends BaseMapper<DistMarketingManagerApplication> {

    IPage<MarketingManagerApplicationVO> selectApplicationPage(Page<MarketingManagerApplicationVO> page,
                                                                 @Param("query") MarketingManagerApplicationQueryDTO query);

    MarketingManagerApplicationVO selectApplicationDetail(@Param("id") Long id);

    MarketingManagerRosterVO selectRosterByUserId(@Param("userId") Long userId);

    IPage<MarketingManagerRosterVO> selectRosterPage(Page<MarketingManagerRosterVO> page,
                                                       @Param("keyword") String keyword,
                                                       @Param("storeId") Long storeId,
                                                       @Param("companyId") Long companyId);
}
