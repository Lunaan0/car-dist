package com.ruoyi.extend.qizong.controller;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.extend.qizong.entity.QizongTestContractCreateDTO;
import com.ruoyi.extend.qizong.service.QizongTestContractService;
import com.ruoyi.server.entity.vo.ContractManageDetailVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 企宗电子签测试合同入口。测试逻辑复用正式合同创建链路，不创建测试专用数据表。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-contract/test/qizong")
public class QizongTestContractController {
    private final QizongTestContractService qizongTestContractService;

    @Log(title = "创建企宗电子签测试合同", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:contract:testElectronicSign')")
    @PostMapping("/region-operation")
    public Result<ContractManageDetailVO> createRegionOperation(
            @Valid @RequestBody QizongTestContractCreateDTO dto) {
        return Result.success(qizongTestContractService.create(dto));
    }
}
