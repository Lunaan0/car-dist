package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistUserBankCard;
import com.ruoyi.backend.entity.dto.AppUserBankCardBindDTO;
import com.ruoyi.backend.entity.vo.AppUserBankCardVO;
import com.ruoyi.backend.mapper.DistUserBankCardMapper;
import com.ruoyi.backend.service.BankCardCryptoService;
import com.ruoyi.backend.service.IDistUserBankCardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用户提现银行卡绑定服务实现。 */
@Service
@RequiredArgsConstructor
public class DistUserBankCardServiceImpl extends ServiceImpl<DistUserBankCardMapper, DistUserBankCard>
    implements IDistUserBankCardService {

    private static final String STATUS_ENABLED = "enabled";
    private final BankCardCryptoService bankCardCryptoService;

    @Override
    public AppUserBankCardVO getCurrentBankCard(Long userId) {
        return toVo(getCurrentBankCardEntity(userId));
    }

    @Override
    public DistUserBankCard getCurrentBankCardEntity(Long userId) {
        return getOne(new LambdaQueryWrapper<DistUserBankCard>()
            .eq(DistUserBankCard::getUserId, userId)
            .eq(DistUserBankCard::getStatus, STATUS_ENABLED)
            .last("LIMIT 1"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppUserBankCardVO bindCurrentBankCard(Long userId, AppUserBankCardBindDTO dto) {
        DistUserBankCard card = getOne(new LambdaQueryWrapper<DistUserBankCard>()
            .eq(DistUserBankCard::getUserId, userId)
            .last("LIMIT 1"));
        if (card == null) {
            card = new DistUserBankCard();
            card.setUserId(userId);
        }
        // 一人一张默认卡。更换操作覆盖绑定记录，既有提现单以后续快照为准，不受此处影响。
        card.setCardHolder(dto.getCardHolder().trim());
        card.setBankName(dto.getBankName().trim());
        card.setBankCardCiphertext(bankCardCryptoService.encrypt(dto.getBankCardNo().trim()));
        card.setStatus(STATUS_ENABLED);
        if (card.getId() == null) {
            save(card);
        } else {
            updateById(card);
        }
        return toVo(card);
    }

    private AppUserBankCardVO toVo(DistUserBankCard card) {
        if (card == null) {
            return null;
        }
        return AppUserBankCardVO.builder()
            .id(card.getId())
            .bankName(card.getBankName())
            .cardLastFour(lastFour(bankCardCryptoService.decrypt(card.getBankCardCiphertext())))
            .build();
    }

    private String lastFour(String bankCardNo) {
        return bankCardNo == null || bankCardNo.length() <= 4
            ? bankCardNo : bankCardNo.substring(bankCardNo.length() - 4);
    }
}
