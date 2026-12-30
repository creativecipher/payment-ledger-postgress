package com.coder.account_service.custom;

import com.coder.account_service.entityLayer.model.BankDetails;
import com.coder.account_service.repository.BankRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// Runs once on every startup, after the tables are created
// Adds a default bank only when the bank_details table is empty
@Component
@RequiredArgsConstructor
public class BankDetailsInitializer implements ApplicationRunner {

    private final BankRepository bankRepository;

    private final Logger logger = LoggerFactory.getLogger(BankDetailsInitializer.class);

    @Override
    public void run(ApplicationArguments args) {
        if (bankRepository.count() > 0) {
            return;
        }

        BankDetails bankDetails = new BankDetails();
        bankDetails.setBankName("My Bank");
        bankDetails.setBranchName("Main Branch");
        bankDetails.setPincode("400001");

        bankDetails = bankRepository.save(bankDetails);
        logger.info("bank_details was empty, default bank added with id {}", bankDetails.getBankId());
    }
}
