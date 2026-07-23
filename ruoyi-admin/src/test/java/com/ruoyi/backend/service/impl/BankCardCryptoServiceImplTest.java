package com.ruoyi.backend.service.impl;

import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BankCardCryptoServiceImplTest {

    @Test
    void shouldEncryptAndDecryptBankCardWithMockKeyWhenSimulationIsEnabled() {
        BankCardCryptoServiceImpl service = new BankCardCryptoServiceImpl("", true);

        String ciphertext = service.encrypt("6222021234567890");

        assertNotEquals("6222021234567890", ciphertext);
        assertEquals("6222021234567890", service.decrypt(ciphertext));
    }

    @Test
    void shouldRejectBankCardCryptoWithoutKeyWhenSimulationIsDisabled() {
        BankCardCryptoServiceImpl service = new BankCardCryptoServiceImpl("", false);

        assertThrows(ServiceException.class, () -> service.encrypt("6222021234567890"));
    }
}
