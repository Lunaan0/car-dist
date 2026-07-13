package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.CartAddDTO;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.vo.CartItemVo;
import com.ruoyi.backend.entity.vo.CartSummaryVO;
import com.ruoyi.backend.entity.vo.MallAccessoryPageVO;
import com.ruoyi.backend.entity.vo.MallAccessoryVo;
import com.ruoyi.backend.entity.vo.MallCartVO;
import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.backend.service.AppMallService;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/**
 * App 商城服务实现。
 * 这里集中处理 App 端配件商城的展示口径和购物车入口，避免控制器直接依赖多个底层服务拼装数据。
 */
@Service
@RequiredArgsConstructor
public class AppMallServiceImpl implements AppMallService {

    private final IDistAccessoryService distAccessoryService;
    private final ICartService cartService;

    @Override
    public MallAccessoryPageVO list(Integer pageNum, Integer pageSize, String accessoryName, Integer categoryType) {
        DistAccessoryPageDTO pageDTO = new DistAccessoryPageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setAccessoryName(accessoryName);
        // App 商城列表只展示已上架商品，状态口径统一固定为上架。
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
        if (!isOnShelf(accessory)) {
            throw new ServiceException("商品不存在或已下架");
        }
        return toVo(accessory);
    }

    @Override
    public void addToCart(CartAddDTO dto, Long userId) {
        cartService.add(dto, userId);
    }

    @Override
    public void decreaseCartItem(Long productId, Long userId) {
        cartService.decrease(productId, userId);
    }

    @Override
    public MallCartVO cart(Long userId) {
        List<CartItemVo> items = cartService.list(userId);

        MallCartVO cart = new MallCartVO();
        cart.setItems(items);
        cart.setSummary(buildSummary(items));
        return cart;
    }

    private boolean isOnShelf(DistAccessory accessory) {
        return accessory != null && "0".equals(accessory.getStatus());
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

    /**
     * 购物车页面需要同时返回商品明细和底部结算汇总。
     * 这里直接基于已查询出的明细计算，避免同一请求重复读取购物车数据。
     */
    private CartSummaryVO buildSummary(List<CartItemVo> items) {
        int totalCount = 0;
        int selectedCount = 0;
        BigDecimal totalPrice = BigDecimal.ZERO;

        for (CartItemVo item : items) {
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            totalCount += quantity;
            if (Boolean.TRUE.equals(item.getSelected())) {
                selectedCount += quantity;
                if (item.getSubtotal() != null) {
                    totalPrice = totalPrice.add(item.getSubtotal());
                }
            }
        }

        CartSummaryVO summary = new CartSummaryVO();
        summary.setTotalCount(totalCount);
        summary.setSelectedCount(selectedCount);
        summary.setTotalPrice(totalPrice);
        return summary;
    }
}
