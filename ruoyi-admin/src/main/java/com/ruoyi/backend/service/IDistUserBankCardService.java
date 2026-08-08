package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistUserBankCard;
import com.ruoyi.backend.entity.dto.AppUserBankCardBindDTO;
import com.ruoyi.backend.entity.vo.AppUserBankCardVO;

/** 用户提现银行卡绑定服务。 */
public interface IDistUserBankCardService extends IService<DistUserBankCard> {

    AppUserBankCardVO getCurrentBankCard(Long userId);

    /**
     * 查询当前启用银行卡实体，仅供提现申请在服务端冻结收款快照使用。
     * 完整卡号密文不得通过 Controller 直接返回给 App。
     */
    DistUserBankCard getCurrentBankCardEntity(Long userId);

    /** 向当前账号已绑定手机号发送绑卡验证码，不接受客户端指定手机号。 */
    void sendBindingSmsCode(Long userId);

    AppUserBankCardVO bindCurrentBankCard(Long userId, AppUserBankCardBindDTO dto);
}
