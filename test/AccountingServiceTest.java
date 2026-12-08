package service;

import data.AccountRepository;
import data.Database;
import data.UserRepository;
import model.Account;
import model.Entry;
import model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountingServiceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void storesHashedPasswordsAndKeepsEachUsersLedgerSeparate() throws Exception {
        String oldPath = System.getProperty("accounting.db");
        System.setProperty("accounting.db", temporaryDirectory.resolve("accounting.db").toString());
        try {
            Database database = new Database();
            AuthService auth = new AuthService(database);
            AccountingService accounting = new AccountingService(database);
            User first = auth.register("First User", "first", "password-one".toCharArray(),
                    "password-one".toCharArray());
            User second = auth.register("Second User", "second", "password-two".toCharArray(),
                    "password-two".toCharArray());

            assertEquals(first.id(), auth.login("first", "password-one".toCharArray()).id());
            assertNull(auth.login("first", "incorrect".toCharArray()));

            AccountRepository repository = new AccountRepository(database);
            Account cash = find(repository.list(first.id()), 101);
            Account capital = find(repository.list(first.id()), 301);
            Entry entry = accounting.addEntry(first.id(), LocalDate.of(2026, 1, 2),
                    "Owner investment", cash.id(), capital.id(), 5_000_000, false);

            assertEquals(5_000_000, accounting.balance(first.id(), cash, false));
            assertEquals(0, accounting.balance(second.id(),
                    find(repository.list(second.id()), 101), true));
            assertEquals("Owner investment", accounting.entries(first.id()).get(0).description());
            assertNotEquals(0, entry.id());
            assertTrue(accounting.financialSummary(first.id()).balanced());

            try (Connection connection = database.open();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT password_hash, salt FROM users WHERE id = ?")) {
                statement.setLong(1, first.id());
                try (ResultSet result = statement.executeQuery()) {
                    result.next();
                    assertNotEquals("password-one", result.getString("password_hash"));
                    assertNotEquals(result.getString("password_hash"), result.getString("salt"));
                }
            }
        } finally {
            if (oldPath == null) {
                System.clearProperty("accounting.db");
            } else {
                System.setProperty("accounting.db", oldPath);
            }
        }
    }

    @Test
    void loginSeedsDefaultAccountsForExistingUsers() throws Exception {
        String oldPath = System.getProperty("accounting.db");
        System.setProperty("accounting.db", temporaryDirectory.resolve("existing-user.db").toString());
        try {
            Database database = new Database();
            User existingUser = new UserRepository(database)
                    .register("Existing User", "existing", "password-123".toCharArray());

            User loggedIn = new AuthService(database).login("existing", "password-123".toCharArray());

            assertEquals(existingUser.id(), loggedIn.id());
            assertEquals(28, new AccountRepository(database).list(existingUser.id()).size());
        } finally {
            if (oldPath == null) {
                System.clearProperty("accounting.db");
            } else {
                System.setProperty("accounting.db", oldPath);
            }
        }
    }

    @Test
    void acceptsPasswordWithExactlyEightCharacters() throws Exception {
        String oldPath = System.getProperty("accounting.db");
        System.setProperty("accounting.db", temporaryDirectory.resolve("eight-character-password.db").toString());
        try {
            AuthService auth = new AuthService(new Database());
            User user = auth.register("Eight Character", "eight",
                    "12345678".toCharArray(), "12345678".toCharArray());

            assertEquals(user.id(), auth.login("eight", "12345678".toCharArray()).id());
        } finally {
            if (oldPath == null) {
                System.clearProperty("accounting.db");
            } else {
                System.setProperty("accounting.db", oldPath);
            }
        }
    }

    @Test
    void recalculatesAnAdjustedBalanceWithoutChangingUnadjustedBalance() throws Exception {
        String oldPath = System.getProperty("accounting.db");
        System.setProperty("accounting.db", temporaryDirectory.resolve("adjustments.db").toString());
        try {
            Database database = new Database();
            User user = new AuthService(database).register("Test User", "tester",
                    "password-123".toCharArray(), "password-123".toCharArray());
            AccountingService accounting = new AccountingService(database);
            List<Account> accounts = accounting.accounts(user.id());
            Account supplies = find(accounts, 103);
            Account suppliesExpense = find(accounts, 510);
            accounting.addEntry(user.id(), LocalDate.now(), "Bought supplies",
                    supplies.id(), find(accounts, 101).id(), 50_000, false);
            accounting.addEntry(user.id(), LocalDate.now(), "Supplies used",
                    suppliesExpense.id(), supplies.id(), 12_500, true);

            assertEquals(50_000, accounting.balance(user.id(), supplies, false));
            assertEquals(37_500, accounting.balance(user.id(), supplies, true));
            assertEquals(12_500, accounting.balance(user.id(), suppliesExpense, true));
        } finally {
            if (oldPath == null) {
                System.clearProperty("accounting.db");
            } else {
                System.setProperty("accounting.db", oldPath);
            }
        }
    }

    @Test
    void createsAndRestoresAValidatedDatabaseBackup() throws Exception {
        String oldPath = System.getProperty("accounting.db");
        System.setProperty("accounting.db", temporaryDirectory.resolve("live.db").toString());
        try {
            Database database = new Database();
            User user = new AuthService(database).register("Backup User", "backup",
                    "password-123".toCharArray(), "password-123".toCharArray());
            AccountingService accounting = new AccountingService(database);
            List<Account> accounts = accounting.accounts(user.id());
            accounting.addEntry(user.id(), LocalDate.now(), "Saved before backup",
                    find(accounts, 101).id(), find(accounts, 301).id(), 25_000, false);

            Path backup = temporaryDirectory.resolve("accounting-backup.db");
            accounting.saveBackup(backup);
            accounting.addEntry(user.id(), LocalDate.now(), "Added after backup",
                    find(accounts, 101).id(), find(accounts, 301).id(), 10_000, false);
            accounting.restoreBackup(backup);

            assertEquals(1, accounting.entries(user.id()).size());
            assertEquals("Saved before backup", accounting.entries(user.id()).get(0).description());
        } finally {
            if (oldPath == null) {
                System.clearProperty("accounting.db");
            } else {
                System.setProperty("accounting.db", oldPath);
            }
        }
    }

    @Test
    void migratesLegacyTransactionAndAccountTables() throws Exception {
        String oldPath = System.getProperty("accounting.db");
        Path legacyDatabase = temporaryDirectory.resolve("legacy.db");
        System.setProperty("accounting.db", legacyDatabase.toString());
        try (Connection connection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + legacyDatabase);
             java.sql.Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE accounts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL,
                        account_number INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL,
                        date TEXT NOT NULL,
                        description TEXT NOT NULL,
                        debit_account_id INTEGER NOT NULL,
                        credit_account_id INTEGER NOT NULL,
                        amount INTEGER NOT NULL
                    )
                    """);
        }

        try {
            Database database = new Database();
            try (Connection connection = database.open();
                 java.sql.Statement accountStatement = connection.createStatement();
                 ResultSet accountColumns = accountStatement.executeQuery("PRAGMA table_info(accounts)");
                 java.sql.Statement transactionStatement = connection.createStatement();
                 ResultSet transactionColumns = transactionStatement.executeQuery("PRAGMA table_info(transactions)")) {
                boolean hasContra = false;
                while (accountColumns.next()) {
                    hasContra |= "is_contra".equalsIgnoreCase(accountColumns.getString("name"));
                }
                boolean hasAdjustment = false;
                while (transactionColumns.next()) {
                    hasAdjustment |= "is_adjustment".equalsIgnoreCase(transactionColumns.getString("name"));
                }
                assertTrue(hasContra);
                assertTrue(hasAdjustment);
            }
        } finally {
            if (oldPath == null) {
                System.clearProperty("accounting.db");
            } else {
                System.setProperty("accounting.db", oldPath);
            }
        }
    }

    @Test
    void migratesLegacyAccountNumbersAndCentAmounts() throws Exception {
        String oldPath = System.getProperty("accounting.db");
        Path legacyDatabase = temporaryDirectory.resolve("legacy-accounting.db");
        System.setProperty("accounting.db", legacyDatabase.toString());
        try (Connection connection = java.sql.DriverManager.getConnection("jdbc:sqlite:" + legacyDatabase);
             java.sql.Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE users (
                        id INTEGER PRIMARY KEY,
                        full_name TEXT NOT NULL,
                        username TEXT NOT NULL UNIQUE,
                        password_hash TEXT NOT NULL,
                        salt TEXT NOT NULL,
                        created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
            statement.execute("""
                    CREATE TABLE accounts (
                        id INTEGER PRIMARY KEY,
                        user_id INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL,
                        is_contra INTEGER NOT NULL DEFAULT 0,
                        UNIQUE(user_id, name)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE transactions (
                        id INTEGER PRIMARY KEY,
                        user_id INTEGER NOT NULL,
                        date TEXT NOT NULL,
                        description TEXT NOT NULL,
                        debit_account_id INTEGER NOT NULL,
                        credit_account_id INTEGER NOT NULL,
                        amount_cents INTEGER NOT NULL CHECK(amount_cents > 0),
                        is_adjustment INTEGER NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    INSERT INTO users(id, full_name, username, password_hash, salt)
                    VALUES(1, 'Legacy User', 'legacy', 'unused', 'unused')
                    """);
            statement.execute("""
                    INSERT INTO accounts(id, user_id, name, type) VALUES
                    (1, 1, 'Cash', 'ASSET'),
                    (2, 1, 'Owner''s Capital', 'EQUITY')
                    """);
            statement.execute("""
                    INSERT INTO transactions(id, user_id, date, description,
                        debit_account_id, credit_account_id, amount_cents)
                    VALUES(1, 1, '2026-01-02', 'Legacy opening entry', 1, 2, 12345)
                    """);
        }

        try {
            Database database = new Database();
            AccountRepository repository = new AccountRepository(database);
            repository.seed(1);
            AccountingService accounting = new AccountingService(database);

            assertEquals(101, find(repository.list(1), 101).number());
            assertEquals(301, find(repository.list(1), 301).number());
            assertEquals(28, repository.list(1).size());
            Account accumulatedDepreciation = find(repository.list(1), 107);
            assertEquals("Accumulated Depreciation – Equipment", accumulatedDepreciation.name());
            assertTrue(accumulatedDepreciation.contra());
            assertEquals("EXPENSE", find(repository.list(1), 500).type());
            assertEquals("Expenses", find(repository.list(1), 500).name());
            assertEquals(12_345, accounting.entries(1).get(0).amountCents());
        } finally {
            if (oldPath == null) {
                System.clearProperty("accounting.db");
            } else {
                System.setProperty("accounting.db", oldPath);
            }
        }
    }

    private static Account find(List<Account> accounts, int number) {
        return accounts.stream().filter(account -> account.number() == number)
                .findFirst().orElseThrow();
    }
}
