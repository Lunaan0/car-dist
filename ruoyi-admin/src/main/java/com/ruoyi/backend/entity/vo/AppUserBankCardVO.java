package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/** App 端展示的当前用户银行卡。 */
@Data
@Builder
@Schema(description = "App 用户已绑定银行卡")
public class AppUserBankCardVO {

    @Schema(description = "银行卡绑定记录 ID", example = "1")
    private Long id;

    @Schema(description = "开户银行名称", example = "中国工商银行")
    private String bankName;

    /** 完整卡号只在绑定请求中接收，任何 App 查询响应均只返回末四位。 */
    @Schema(description = "银行卡末四位", example = "0123")
    private String cardLastFour;
}
