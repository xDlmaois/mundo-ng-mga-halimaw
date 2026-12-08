package data;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Database {
    private final String url;
    private final Path file;

    public Database() throws Exception {
        String configuredPath = System.getProperty("accounting.db");
        file = configuredPath == null || configuredPath.isBlank()
                ? Path.of(System.getProperty("user.home"), ".accounting-system", "accounting.db")
                : Path.of(configuredPath).toAbsolutePath();
        Files.createDirectories(file.getParent());
        url = "jdbc:sqlite:" + file;
        initialize();
    }

    public Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    private void initialize() throws SQLException {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        full_name TEXT NOT NULL,
                        username TEXT NOT NULL COLLATE NOCASE UNIQUE,
                        password_hash TEXT NOT NULL,
                        salt TEXT NOT NULL,
                        created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS accounts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                        account_number INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL CHECK(type IN ('ASSET','LIABILITY','EQUITY','INCOME','EXPENSE')),
                        is_contra INTEGER NOT NULL DEFAULT 0 CHECK(is_contra IN (0,1)),
                        UNIQUE(user_id, account_number),
                        UNIQUE(user_id, name)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                        date TEXT NOT NULL,
                        description TEXT NOT NULL,
                        debit_account_id INTEGER NOT NULL REFERENCES accounts(id),
                        credit_account_id INTEGER NOT NULL REFERENCES accounts(id),
                        amount INTEGER NOT NULL CHECK(amount > 0),
                        is_adjustment INTEGER NOT NULL DEFAULT 0 CHECK(is_adjustment IN (0,1)),
                        created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        CHECK(debit_account_id <> credit_account_id)
                    )
                    """);
            ensureColumn(statement, "accounts", "account_number",
                    "INTEGER NOT NULL DEFAULT 0");
            migrateLegacyAccountNumbers(connection);
            ensureColumn(statement, "accounts", "is_contra",
                    "INTEGER NOT NULL DEFAULT 0 CHECK(is_contra IN (0,1))");
            boolean hasAmount = hasColumn(statement, "transactions", "amount");
            if (!hasAmount) {
                ensureColumn(statement, "transactions", "amount",
                        "INTEGER NOT NULL DEFAULT 0");
            }
            if (hasColumn(statement, "transactions", "amount_cents")) {
                statement.executeUpdate("""
                        UPDATE transactions SET amount = amount_cents
                        WHERE amount = 0 AND amount_cents > 0
                        """);
            }
            ensureColumn(statement, "transactions", "is_adjustment",
                    "INTEGER NOT NULL DEFAULT 0 CHECK(is_adjustment IN (0,1))");
            statement.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_accounts_user_number "
                    + "ON accounts(user_id, account_number)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_accounts_user ON accounts(user_id, account_number)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_transactions_user_date ON transactions(user_id, date, id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_transactions_user_adjustment ON transactions(user_id, is_adjustment)");
        }
    }

    private static void ensureColumn(Statement statement, String tableName, String columnName,
                                     String columnDefinition) throws SQLException {
        if (!hasColumn(statement, tableName, columnName)) {
            statement.execute("ALTER TABLE " + tableName + " ADD COLUMN "
                    + columnName + " " + columnDefinition);
        }
    }

    private static boolean hasColumn(Statement statement, String tableName, String columnName)
            throws SQLException {
        try (ResultSet columns = statement.executeQuery("PRAGMA table_info(" + tableName + ")")) {
            while (columns.next()) {
                if (columnName.equalsIgnoreCase(columns.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void migrateLegacyAccountNumbers(Connection connection) throws SQLException {
        Map<Long, Set<Integer>> usedNumbers = new HashMap<>();
        try (Statement query = connection.createStatement();
             ResultSet rows = query.executeQuery(
                     "SELECT user_id, account_number FROM accounts WHERE account_number <> 0")) {
            while (rows.next()) {
                usedNumbers.computeIfAbsent(rows.getLong("user_id"), ignored -> new HashSet<>())
                        .add(rows.getInt("account_number"));
            }
        }

        List<LegacyAccount> legacyAccounts = new ArrayList<>();
        try (Statement query = connection.createStatement();
             ResultSet rows = query.executeQuery(
                     "SELECT id, user_id, name FROM accounts WHERE account_number = 0 ORDER BY id")) {
            while (rows.next()) {
                legacyAccounts.add(new LegacyAccount(rows.getLong("id"),
                        rows.getLong("user_id"), rows.getString("name")));
            }
        }

        try (var update = connection.prepareStatement(
                "UPDATE accounts SET account_number = ? WHERE id = ?")) {
            for (LegacyAccount account : legacyAccounts) {
                Set<Integer> userNumbers = usedNumbers.computeIfAbsent(
                        account.userId(), ignored -> new HashSet<>());
                int number = preferredAccountNumber(account.name());
                if (number == 0 || userNumbers.contains(number)) {
                    number = Math.toIntExact(10_000L + account.id());
                    while (userNumbers.contains(number)) {
                        number = Math.incrementExact(number);
                    }
                }
                update.setInt(1, number);
                update.setLong(2, account.id());
                update.executeUpdate();
                userNumbers.add(number);
            }
        } catch (ArithmeticException exception) {
            throw new SQLException("A legacy account number is outside the supported range.", exception);
        }
    }

    private static int preferredAccountNumber(String accountName) {
        return switch (accountName.strip().toLowerCase(java.util.Locale.ROOT)) {
            case "cash" -> 101;
            case "accounts receivable" -> 102;
            case "supplies" -> 103;
            case "prepaid insurance" -> 104;
            case "prepaid rent" -> 105;
            case "equipment" -> 106;
            case "accumulated depreciation equipment",
                 "accumulated depreciation – equipment",
                 "accumulated depreciation - equipment" -> 107;
            case "furniture", "furniture and fixtures" -> 108;
            case "vehicles" -> 109;
            case "accounts payable" -> 201;
            case "unearned revenue" -> 202;
            case "notes payable" -> 203;
            case "salaries payable" -> 204;
            case "owner's capital" -> 301;
            case "owner's drawing", "owner's drawings" -> 302;
            case "service revenue" -> 401;
            case "sales revenue" -> 402;
            case "expenses" -> 500;
            case "advertising expense" -> 501;
            case "utilities expense" -> 502;
            case "salaries expense" -> 503;
            case "maintenance expense" -> 504;
            case "professional fees expense" -> 505;
            case "repairs expense" -> 506;
            case "rent expense" -> 507;
            case "interest expense" -> 508;
            case "insurance expense" -> 509;
            case "supplies expense" -> 510;
            case "depreciation expense" -> 511;
            case "inventory" -> 512;
            case "cost of goods sold" -> 513;
            case "prepaid expenses" -> 514;
            default -> 0;
        };
    }

    private record LegacyAccount(long id, long userId, String name) {
    }

    public Path getFile() {
        return file;
    }

    public void saveBackup(Path destination) throws Exception {
        Path target = destination.toAbsolutePath();
        if (target.equals(file)) {
            throw new IllegalArgumentException("Choose a different file for the backup.");
        }
        Files.createDirectories(target.getParent());
        Path temporary = target.resolveSibling(target.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            try (Connection connection = open();
                 PreparedStatement statement = connection.prepareStatement("VACUUM INTO ?")) {
                statement.setString(1, temporary.toString());
                statement.execute();
            }
            replaceFile(temporary, target);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public void restoreBackup(Path source) throws Exception {
        Path backup = source.toAbsolutePath();
        if (!Files.isRegularFile(backup) || backup.equals(file)) {
            throw new IllegalArgumentException("Choose a valid database backup file.");
        }
        Path temporary = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".restore");
        try {
            Files.copy(backup, temporary, StandardCopyOption.REPLACE_EXISTING);
            validateBackup(temporary);
            Files.deleteIfExists(Path.of(file + "-wal"));
            Files.deleteIfExists(Path.of(file + "-shm"));
            replaceFile(temporary, file);
            initialize();
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void validateBackup(Path candidate) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + candidate);
             Statement statement = connection.createStatement();
             ResultSet integrity = statement.executeQuery("PRAGMA integrity_check")) {
            if (!integrity.next() || !"ok".equalsIgnoreCase(integrity.getString(1))) {
                throw new IllegalArgumentException("The selected file is not a valid SQLite database backup.");
            }
        } catch (SQLException exception) {
            throw new IllegalArgumentException("The selected file is not a valid SQLite database backup.", exception);
        }
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + candidate);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN (?, ?, ?)")) {
            statement.setString(1, "users");
            statement.setString(2, "accounts");
            statement.setString(3, "transactions");
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || result.getInt(1) != 3) {
                    throw new IllegalArgumentException("The selected database does not contain Accounting System data.");
                }
            }
        }
    }

    private static void replaceFile(Path source, Path destination) throws Exception {
        try {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
