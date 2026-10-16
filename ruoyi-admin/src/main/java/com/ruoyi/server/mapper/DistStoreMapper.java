package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.vo.DistStoreManageVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * <p>
 * 分销门店表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface DistStoreMapper extends BaseMapper<DistStore> {

    IPage<DistStoreManageVo> selectManagePage(Page<DistStoreManageVo> page,
                                              @Param("storeName") String storeName,
                                              @Param("status") String status,
                                              @Param("contractStatus") String contractStatus,
                                              @Param("storeIds") List<Long> storeIds);

    List<DistStoreManageVo> selectManageList(@Param("storeName") String storeName,
                                             @Param("status") String status,
                                             @Param("contractStatus") String contractStatus,
                                             @Param("storeIds") List<Long> storeIds);

    DistStoreManageVo selectManageById(@Param("id") Long id);

    /** 审核与证明上传共用该行锁，避免附件更新后仍按旧版本生效。 */
    DistStore selectByIdForUpdate(@Param("id") Long id);
}
