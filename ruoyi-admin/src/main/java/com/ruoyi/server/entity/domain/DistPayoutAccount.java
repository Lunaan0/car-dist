package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** 仅供服务端使用，不返回实体；每次绑定增加版本，提现保存本次版本及密文快照。 */
@Getter
@Setter
@TableName("dist_payout_account")
public class DistPayoutAccount {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String provider;
    private String accountEnvironment;
    private Long revision;
    @JsonIgnore private String accountCiphertext;
    @JsonIgnore private String realNameCiphertext;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
