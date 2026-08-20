package com.ruoyi.backend.controller.app.store;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.StoreAccessoryInventoryAdjustDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryInventoryQueryDTO;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryFlowVO;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryVO;
import com.ruoyi.backend.service.StoreAccessoryInventoryService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店 App 配件库存维护接口。 */
@Tag(name = "AppStoreAccessoryInventory", description = "App 门店端配件库存接口")
@RestController
@RequestMapping("/app/store/accessory-inventory")
@RequiredArgsConstructor
public class AppStoreAccessoryInventoryController {

    private final StoreAccessoryInventoryService storeAccessoryInventoryService;

    @Operation(summary = "查询本门店配件库存", description = "返回全部配件及当前门店库存；未维护过的配件按零库存返回。")
    @GetMapping
    public AjaxResult list(@Valid StoreAccessoryInventoryQueryDTO queryDTO) {
        IPage<StoreAccessoryInventoryVO> page = storeAccessoryInventoryService
            .listInventoryForStoreUser(getRequiredDistUserId(), queryDTO);
        return AjaxResult.success(page);
    }

    @Operation(summary = "调整本门店配件库存", description = "支持入库、出库和盘点；出库库存不足会被拒绝。")
    @PutMapping("/{accessoryId}/adjust")
    public AjaxResult adjust(
            @Parameter(description = "配件ID", required = true, example = "1001") @PathVariable Long accessoryId,
            @Valid @RequestBody StoreAccessoryInventoryAdjustDTO adjustDTO) {
        storeAccessoryInventoryService.adjustForStoreUser(getRequiredDistUserId(), accessoryId, adjustDTO);
        return AjaxResult.success();
    }

    @Operation(summary = "查询本门店配件库存流水", description = "返回人工调整、订单扣减和取消回补的库存流水。")
    @GetMapping("/flows")
    public AjaxResult flows(@Valid StoreAccessoryInventoryQueryDTO queryDTO) {
        IPage<StoreAccessoryInventoryFlowVO> page = storeAccessoryInventoryService
            .listFlowsForStoreUser(getRequiredDistUserId(), queryDTO.getAccessoryId(), queryDTO);
        return AjaxResult.success(page);
    }
}
