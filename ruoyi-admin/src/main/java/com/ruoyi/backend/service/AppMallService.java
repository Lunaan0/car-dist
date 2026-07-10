package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.MallAccessoryPageVO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;

/**
 * App 商城配件服务。
 * 这里统一承接 App 侧商城接口的查询条件组装、上架校验和返回数据转换，
 * controller 只负责接收参数并返回统一响应，避免把业务逻辑散落在控制层。
 */
public interface AppMallService {

    /**
     * 查询 App 商城已上架配件分页列表。
     *
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @param accessoryName 配件名称模糊查询条件
     * @param categoryType 配件分类编码
     * @return App 商城分页结果
     */
    MallAccessoryPageVO list(Integer pageNum, Integer pageSize, String accessoryName, Integer categoryType);

    /**
     * 查询 App 商城配件详情。
     *
     * @param id 配件商品 ID
     * @return 已上架配件详情
     */
    MallAccessoryVo detail(Long id);
}
