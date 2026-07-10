package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.vo.MallAccessoryPageVO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;
import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.backend.service.AppMallService;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * App 商城服务实现。
 * 这里把 App 侧专属的查询规则和视图转换集中管理，
 * 这样管理端的 DistAccessoryService 继续只负责原始配件数据查询，
 * App 端需要的“只看已上架商品”“转商城展示 VO”等规则都不会混到 controller 中。
 */
@Service
@RequiredArgsConstructor
public class AppMallServiceImpl implements AppMallService {

    private final IDistAccessoryService distAccessoryService;

    @Override
    public MallAccessoryPageVO list(Integer pageNum, Integer pageSize, String accessoryName, Integer categoryType) {
        DistAccessoryPageDTO pageDTO = new DistAccessoryPageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setAccessoryName(accessoryName);
        // App 商城列表只展示已上架商品，这里统一固定为上架状态。
        pageDTO.setStatus("0");
        if (categoryType != null) {
            pageDTO.setCategoryType(CategoryType.getByCode(categoryType));
        }

        IPage<DistAccessory> result = distAccessoryService.listPage(pageDTO);
        List<MallAccessoryVo> records = result.getRecords().stream()
            .map(this::toVo)
            .collect(Collectors.toList());

        MallAccessoryPageVO data = new MallAccessoryPageVO();
        data.setTotal(result.getTotal());
        data.setPages(result.getPages());
        data.setCurrent(result.getCurrent());
        data.setSize(result.getSize());
        data.setRecords(records);
        return data;
    }

    @Override
    public MallAccessoryVo detail(Long id) {
        DistAccessory accessory = distAccessoryService.getById(id);
        // App 端详情只允许查看已上架商品，未上架或不存在统一按“商品不存在”处理。
        if (accessory == null || !"0".equals(accessory.getStatus())) {
            throw new ServiceException("商品不存在");
        }
        return toVo(accessory);
    }

    /**
     * 将后台配件实体转换成 App 商城展示 VO。
     * 这里保留原始字段值，只做字段搬运和枚举名称补充，不做价格文案拼接。
     */
    private MallAccessoryVo toVo(DistAccessory entity) {
        MallAccessoryVo vo = new MallAccessoryVo();
        vo.setId(entity.getId());
        vo.setCategoryType(entity.getCategoryType() != null ? entity.getCategoryType().getCode() : null);
        vo.setCategoryTypeName(entity.getCategoryType() != null ? entity.getCategoryType().getName() : null);
        vo.setAccessoryName(entity.getAccessoryName());
        vo.setAccessoryImage(entity.getAccessoryImage());
        vo.setApplicableModel(entity.getApplicableModel());
        vo.setSpecification(entity.getSpecification());
        vo.setWarrantyDesc(entity.getWarrantyDesc());
        vo.setPrice(entity.getPrice());
        vo.setMarketPrice(entity.getMarketPrice());
        vo.setStock(entity.getStock());
        vo.setUnit(entity.getUnit());
        vo.setTags(entity.getTags());
        return vo;
    }
}
