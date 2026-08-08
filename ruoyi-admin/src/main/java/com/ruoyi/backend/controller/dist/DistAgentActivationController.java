package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAgentActivation;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAgentActivationMapper;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.AgentActivationService;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 后台代理开通向导和签约台账。 */
@RestController
@RequestMapping("/dist-agent-activation")
@RequiredArgsConstructor
public class DistAgentActivationController {
    private final DistAgentActivationMapper activationMapper;
    private final DistUserMapper userMapper;
    private final DistCompanyMapper companyMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final AgentActivationService activationService;
    private final IDistContractSignRecordService contractService;

    @PreAuthorize("@ss.hasPermi('dist:agentActivation:list')")
    @GetMapping("/list")
    public Result<Page<Map<String, Object>>> list(Integer pageNum, Integer pageSize,
                                                  String status, String agentLevel) {
        long current = pageNum == null ? 1 : Math.max(pageNum, 1);
        long size = pageSize == null ? 10 : Math.max(1, Math.min(pageSize, 100));
        List<DistUserRoleType> roles = switch (Objects.toString(agentLevel, "")) {
            case "province" -> List.of(DistUserRoleType.PROVINCE_AGENT);
            case "city" -> List.of(DistUserRoleType.CITY_AGENT);
            case "district" -> List.of(DistUserRoleType.DISTRICT_AGENT);
            default -> List.of(DistUserRoleType.PROVINCE_AGENT, DistUserRoleType.CITY_AGENT,
                DistUserRoleType.DISTRICT_AGENT);
        };
        // 新建代理在生成开通记录前也必须出现在向导中，避免只能手工调用 start 接口。
        List<Map<String, Object>> rows = userMapper.selectList(new LambdaQueryWrapper<DistUser>()
                .in(DistUser::getRoleType, roles).orderByDesc(DistUser::getId)).stream()
            .map(user -> toRow(user, activationService.getByUserId(user.getId())))
            .filter(row -> status == null || status.isBlank()
                || status.equals(Objects.toString(row.get("activationStatus"), "")))
            .toList();
        long offset = (current - 1) * size;
        List<Map<String, Object>> records = offset >= rows.size() ? List.of()
            : rows.subList((int) offset, (int) Math.min(offset + size, rows.size()));
        Page<Map<String, Object>> result = new Page<>(current, size, rows.size());
        result.setRecords(records);
        return Result.success(result);
    }

    @Log(title = "代理开通并发起经营协议", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentActivation:start')")
    @PostMapping("/{userId}/start")
    public Result<Object> start(@PathVariable Long userId) {
        activationService.ensurePreparing(userId);
        return Result.success(contractService.prepareRegionOperationContract(userId));
    }

    @Log(title = "暂停代理账号", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentActivation:suspend')")
    @PostMapping("/{userId}/suspend")
    public Result<Void> suspend(@PathVariable Long userId,
                                @RequestParam(defaultValue = "后台暂停") String reason) {
        activationService.suspend(userId, reason);
        return Result.success();
    }

    private Map<String, Object> toRow(DistAgentActivation item) {
        return toRow(userMapper.selectById(item.getUserId()), item);
    }

    private Map<String, Object> toRow(DistUser user, DistAgentActivation item) {
        Long companyId = item == null ? (user == null ? null : user.getCompanyId()) : item.getCompanyId();
        DistCompany company = companyId == null ? null : companyMapper.selectById(companyId);
        Long contractRecordId = item == null ? null : item.getContractRecordId();
        DistContractSignRecord contract = contractRecordId == null ? null
            : contractMapper.selectById(contractRecordId);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", item == null ? null : item.getId());
        row.put("userId", user == null ? null : user.getId());
        row.put("userName", user == null ? "" : Objects.toString(user.getRealName(), user.getUsername()));
        row.put("phone", user == null ? "" : Objects.toString(user.getPhone(), ""));
        row.put("companyId", companyId);
        row.put("companyName", company == null ? "" : company.getCompanyName());
        row.put("agentLevel", item == null ? roleLevel(user) : item.getAgentLevel());
        row.put("activationStatus", item == null ? AgentActivationService.PREPARING : item.getActivationStatus());
        row.put("companyTencentStatus", company == null ? "" : company.getTencentStatus());
        row.put("contractRecordId", contractRecordId);
        row.put("contractNo", contract == null ? "" : contract.getContractNo());
        row.put("contractStatus", contract == null || contract.getContractStatus() == null ? "" : contract.getContractStatus().getCode());
        row.put("activatedAt", item == null ? null : item.getActivatedAt());
        row.put("failureReason", item == null ? null : item.getFailureReason());
        return row;
    }

    private String roleLevel(DistUser user) {
        if (user == null || user.getRoleType() == null) return "";
        return switch (user.getRoleType()) {
            case PROVINCE_AGENT -> "province";
            case CITY_AGENT -> "city";
            case DISTRICT_AGENT -> "district";
            default -> "";
        };
    }
}
