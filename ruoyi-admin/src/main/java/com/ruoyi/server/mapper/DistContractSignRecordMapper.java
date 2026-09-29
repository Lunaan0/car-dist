package com.ruoyi.server.mapper;

import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

/**
 * <p>
 * 统一合同签署记录表 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
public interface DistContractSignRecordMapper extends BaseMapper<DistContractSignRecord> {

    DistContractSignRecord selectByIdForUpdate(@Param("id") Long id);

}
