package com.example.opencourt.user.locking;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class AppUserLockerIntegrationTest {

    @ServiceConnection
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private AppUserLocker appUserLocker;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void shouldLockPairWithinTransaction() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertDoesNotThrow(() -> transactionTemplate.executeWithoutResult(
                status -> appUserLocker.lockPairForNoKeyUpdate(1L, 2L)));
    }

    @Test
    void shouldThrowsExceptionWithoutTransaction() {
        assertThrows(IllegalTransactionStateException.class, () -> appUserLocker.lockPairForNoKeyUpdate(1L, 2L));
    }
}
