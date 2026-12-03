package fr.fms.mongodb_bank.config;

import fr.fms.mongodb_bank.entities.AccountStatus;
import fr.fms.mongodb_bank.entities.BankAccount;
import fr.fms.mongodb_bank.entities.Customer;
import fr.fms.mongodb_bank.entities.Deposit;
import fr.fms.mongodb_bank.entities.Transfer;
import fr.fms.mongodb_bank.entities.Withdrawal;
import fr.fms.mongodb_bank.repositories.BankAccountRepository;
import fr.fms.mongodb_bank.repositories.CustomerRepository;
import fr.fms.mongodb_bank.repositories.TransactionRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Configuration(proxyBeanMethods = false)
public class DataInitializer {

    /**
     * Registers an opt-in demo seed. Normal startup does not read or modify the
     * banking collections through this initializer.
     */
    @Bean
    @ConditionalOnProperty(name = "bank.demo.seed", havingValue = "true")
    CommandLineRunner initDatabase(CustomerRepository customers, BankAccountRepository accounts,
                                   TransactionRepository transactions) {
        return new DemoSeedRunner(customers, accounts, transactions);
    }

    private record DemoSeedRunner(CustomerRepository customers, BankAccountRepository accounts,
                                  TransactionRepository transactions) implements CommandLineRunner, Ordered {

        @Override
        public int getOrder() {
            return Ordered.HIGHEST_PRECEDENCE;
        }

        /**
         * Inserts the fixture only if all three banking collections are empty.
         * Stable IDs prevent duplicate fixtures during concurrent seed attempts.
         * If a standalone MongoDB insert fails partway, a rerun leaves the partial
         * fixture untouched instead of attempting a reset or repair.
         */
        @Override
        public void run(String... args) {
            if (customers.count() != 0 || accounts.count() != 0 || transactions.count() != 0) {
                System.out.println("Demo seed skipped: the banking collections are not all empty.");
                return;
            }

            var firstCustomer = new Customer("demo-customer-1", "Camille", "Moreau",
                    "camille@example.invalid", "Demo address A");
            var secondCustomer = new Customer("demo-customer-2", "Sacha", "Martin",
                    "sacha@example.invalid", "Demo address B");
            var thirdCustomer = new Customer("demo-customer-3", "Alex", "Bernard",
                    "alex@example.invalid", "Demo address C");

            LocalDate today = LocalDate.now();
            var first = new BankAccount("demo-account-1", "US123456789", 7_000_000_000.50,
                    today, AccountStatus.ACTIVE, firstCustomer.getId());
            var second = new BankAccount("demo-account-2", "US987654321", 57_000_000.26,
                    today, AccountStatus.ACTIVE, secondCustomer.getId());
            var third = new BankAccount("demo-account-3", "US0000000000", 0.0,
                    today, AccountStatus.ACTIVE, thirdCustomer.getId());

            LocalDateTime now = LocalDateTime.now();
            var deposit = new Deposit();
            deposit.setId("demo-transaction-1");
            deposit.setAmount(557.26);
            deposit.setTransactionDate(now);
            deposit.setDescription("Cash deposit");
            deposit.setSourceAccountId(first.getId());
            deposit.setPaymentMethod("Cash");

            var withdrawal = new Withdrawal();
            withdrawal.setId("demo-transaction-2");
            withdrawal.setAmount(79.90);
            withdrawal.setTransactionDate(now);
            withdrawal.setDescription("ATM withdrawal");
            withdrawal.setSourceAccountId(second.getId());
            withdrawal.setFee(1.50);

            var transfer = new Transfer();
            transfer.setId("demo-transaction-3");
            transfer.setAmount(2_000_000.00);
            transfer.setTransactionDate(now);
            transfer.setDescription("Bank transfer");
            transfer.setSourceAccountId(first.getId());
            transfer.setDestinationAccountId(third.getId());
            transfer.setReason("Demo transfer");

            first.setBalance(first.getBalance() + deposit.getAmount() - transfer.getAmount());
            second.setBalance(second.getBalance() - withdrawal.getAmount() - withdrawal.getFee());
            third.setBalance(third.getBalance() + transfer.getAmount());

            customers.insert(List.of(firstCustomer, secondCustomer, thirdCustomer));
            accounts.insert(List.of(first, second, third));
            transactions.insert(List.of(deposit, withdrawal, transfer));

            System.out.println("Demo data inserted.");
        }
    }
}
