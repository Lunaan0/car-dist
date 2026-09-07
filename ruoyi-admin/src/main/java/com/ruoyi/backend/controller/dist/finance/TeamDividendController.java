package com.ruoyi.backend.controller.dist.finance;

import com.ruoyi.backend.entity.dto.TeamDividendRequest;
import com.ruoyi.backend.service.TeamDividendService;
import com.ruoyi.backend.service.TeamDividendRecoveryService;
import com.ruoyi.common.core.domain.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-finance-center/team-dividend")
@PreAuthorize("@ss.hasPermi('dist:finance:dividend:manage')")
public class TeamDividendController {
    private final TeamDividendService service;
    private final TeamDividendRecoveryService recovery;
    @PostMapping("/list") public Result<?> list(@RequestBody TeamDividendRequest r) { return Result.success(service.list(r)); }
    @PostMapping("/statistics") public Result<?> statistics(@RequestBody TeamDividendRequest r) { return Result.success(service.statistics(r)); }
    @PostMapping("/preview") public Result<?> preview(@RequestBody TeamDividendRequest r) { return Result.success(service.preview(r)); }
    @PostMapping("/create") public Result<?> create(@RequestBody TeamDividendRequest r) { return Result.success(service.create(r)); }
    @PostMapping("/{id}/adjust") public Result<?> adjust(@PathVariable Long id,@RequestBody TeamDividendRequest r) { service.adjust(id,r); return Result.success(); }
    @PostMapping("/{id}/settle") public Result<?> settle(@PathVariable Long id,@RequestBody TeamDividendRequest r) { service.settle(id,r); return Result.success(); }
    @PostMapping("/{id}/cancel") public Result<?> cancel(@PathVariable Long id,@RequestBody TeamDividendRequest r) { service.cancel(id,r); return Result.success(); }
    @PostMapping("/history") public Result<?> history(@RequestBody TeamDividendRequest r) { return Result.success(service.history(r)); }
    @GetMapping("/{id}") public Result<?> detail(@PathVariable Long id) { return Result.success(service.detail(id)); }
    @PostMapping("/{id}/orders") public Result<?> orders(@PathVariable Long id,@RequestBody TeamDividendRequest r) { return Result.success(service.orders(id,r)); }
    @GetMapping("/recoveries") public Result<?> recoveries(@RequestParam(defaultValue="1") int pageNum,@RequestParam(defaultValue="20") int pageSize) { return Result.success(recovery.list(pageNum,pageSize)); }
    public record RecoveryConfirm(Long amountCents,String reason) { }
    @PostMapping("/recoveries/{id}/confirm") public Result<?> confirm(@PathVariable Long id,@RequestBody RecoveryConfirm r) { recovery.confirm(id,r.amountCents(),r.reason()); return Result.success(); }
}
