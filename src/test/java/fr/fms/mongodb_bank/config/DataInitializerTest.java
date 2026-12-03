package fr.fms.mongodb_bank.config;

import fr.fms.mongodb_bank.entities.BankAccount;
import fr.fms.mongodb_bank.entities.Transfer;
import fr.fms.mongodb_bank.repositories.BankAccountRepository;
import fr.fms.mongodb_bank.repositories.CustomerRepository;
import fr.fms.mongodb_bank.repositories.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.Ordered;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DataInitializerTest {

    private CustomerRepository customers;
    private BankAccountRepository accounts;
    private TransactionRepository transactions;
    private CommandLineRunner initializer;

    @BeforeEach
    void setUp() {
        customers = mock(CustomerRepository.class);
        accounts = mock(BankAccountRepository.class);
        transactions = mock(TransactionRepository.class);
        initializer = new DataInitializer().initDatabase(customers, accounts, transactions);
    }

    @Test
    void registersTheRunnerOnlyOnExplicitOptIn() {
        var context = new ApplicationContextRunner()
                .withUserConfiguration(DataInitializer.class)
                .withBean(CustomerRepository.class, () -> customers)
                .withBean(BankAccountRepository.class, () -> accounts)
                .withBean(TransactionRepository.class, () -> transactions);

        context.run(app -> assertThat(app).doesNotHaveBean("initDatabase"));
        context.withPropertyValues("bank.demo.seed=false")
                .run(app -> assertThat(app).doesNotHaveBean("initDatabase"));
        context.withPropertyValues("bank.demo.seed=true")
                .run(app -> assertThat(app).hasBean("initDatabase"));
        assertThat(((Ordered) initializer).getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }

    @Test
    void seedsEmptyCollectionsWithLinkedRecordsAndNeverInsertsOnRerun() throws Exception {
        when(customers.count()).thenReturn(0L, 3L);
        initializer.run();
        initializer.run();

        var order = inOrder(customers, accounts, transactions);
        order.verify(customers).count();
        order.verify(accounts).count();
        order.verify(transactions).count();
        order.verify(customers).insert(anyList());
        order.verify(accounts).insert(anyList());
        order.verify(transactions).insert(anyList());
        order.verify(customers).count();
        order.verifyNoMoreInteractions();
        org.mockito.Mockito.verifyNoMoreInteractions(customers, accounts, transactions);
    }

    @Test
    void preservesExistingTransactionsEvenIfOtherCollectionsAreEmpty() throws Exception {
        when(transactions.count()).thenReturn(1L);
        initializer.run();

        var order = inOrder(customers, accounts, transactions);
        order.verify(customers).count();
        order.verify(accounts).count();
        order.verify(transactions).count();
        org.mockito.Mockito.verifyNoMoreInteractions(customers, accounts, transactions);
    }

    @Test
    void leavesPartialSeedUntouchedAfterAnInsertFailure() throws Exception {
        when(customers.count()).thenReturn(0L, 3L);
        when(accounts.insert(anyList())).thenThrow(new IllegalStateException("injected insert failure"));

        assertThatThrownBy(() -> initializer.run()).isInstanceOf(IllegalStateException.class);
        initializer.run();

        var order = inOrder(customers, accounts, transactions);
        order.verify(customers).count();
        order.verify(accounts).count();
        order.verify(transactions).count();
        order.verify(customers).insert(anyList());
        order.verify(accounts).insert(anyList());
        order.verify(customers).count();
        org.mockito.Mockito.verifyNoMoreInteractions(customers, accounts, transactions);
    }

    @Test
    void calculatesBalancesBeforeInsertingAccounts() throws Exception {
        when(accounts.insert(anyList())).thenAnswer(invocation -> {
            List<BankAccount> fixture = invocation.getArgument(0);
            assertThat(fixture).hasSize(3);
            assertThat(fixture.get(0).getCustomerId()).isEqualTo("demo-customer-1");
            assertThat(fixture.get(2).getBalance()).isEqualTo(2_000_000.0);
            return fixture;
        });
        when(transactions.insert(anyList())).thenAnswer(invocation -> {
            List<?> fixture = invocation.getArgument(0);
            assertThat(fixture).hasSize(3);
            assertThat(((Transfer) fixture.get(2)).getDestinationAccountId()).isEqualTo("demo-account-3");
            return fixture;
        });
        initializer.run();
    }
}
