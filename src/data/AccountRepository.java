package data;

import model.Account;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class AccountRepository {
    private static final Object[][] DEFAULT_ACCOUNTS = {
            {101, "Cash", "ASSET", false},
            {102, "Accounts Receivable", "ASSET", false},
            {103, "Supplies", "ASSET", false},
            {104, "Prepaid Insurance", "ASSET", false},
            {105, "Prepaid Rent", "ASSET", false},
            {106, "Equipment", "ASSET", false},
            {107, "Accumulated Depreciation – Equipment", "ASSET", true},
            {108, "Furniture", "ASSET", false},
            {109, "Vehicles", "ASSET", false},
            {201, "Accounts Payable", "LIABILITY", false},
            {202, "Unearned Revenue", "LIABILITY", false},
            {203, "Notes Payable", "LIABILITY", false},
            {204, "Salaries Payable", "LIABILITY", false},
            {301, "Owner's Capital", "EQUITY", false},
            {302, "Owner's Drawings", "EQUITY", true},
            {401, "Service Revenue", "INCOME", false},
            {500, "Expenses", "EXPENSE", false},
            {501, "Advertising Expense", "EXPENSE", false},
            {502, "Utilities Expense", "EXPENSE", false},
            {503, "Salaries Expense", "EXPENSE", false},
            {504, "Maintenance Expense", "EXPENSE", false},
            {505, "Professional Fees Expense", "EXPENSE", false},
            {506, "Repairs Expense", "EXPENSE", false},
            {507, "Rent Expense", "EXPENSE", false},
            {508, "Interest Expense", "EXPENSE", false},
            {509, "Insurance Expense", "EXPENSE", false},
            {510, "Supplies Expense", "EXPENSE", false},
            {511, "Depreciation Expense", "EXPENSE", false}
    };

    private final Database database;

    public AccountRepository(Database database) {
        this.database = database;
    }

    public void seed(long userId) throws SQLException {
        String sql = "INSERT OR IGNORE INTO accounts(user_id, account_number, name, type, is_contra) VALUES(?,?,?,?,?)";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Object[] account : DEFAULT_ACCOUNTS) {
                statement.setLong(1, userId);
                statement.setInt(2, (Integer) account[0]);
                statement.setString(3, (String) account[1]);
                statement.setString(4, (String) account[2]);
                statement.setInt(5, (Boolean) account[3] ? 1 : 0);
                statement.addBatch();
            }
            statement.executeBatch();
        }
        String updateSql = "UPDATE accounts SET name = ?, type = ?, is_contra = ? "
                + "WHERE user_id = ? AND account_number = ?";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(updateSql)) {
            for (Object[] account : DEFAULT_ACCOUNTS) {
                statement.setString(1, (String) account[1]);
                statement.setString(2, (String) account[2]);
                statement.setInt(3, (Boolean) account[3] ? 1 : 0);
                statement.setLong(4, userId);
                statement.setInt(5, (Integer) account[0]);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public List<Account> list(long userId) throws SQLException {
        String sql = "SELECT id, user_id, account_number, name, type, is_contra FROM accounts WHERE user_id = ? ORDER BY account_number";
        List<Account> accounts = new ArrayList<>();
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    accounts.add(map(result));
                }
            }
        }
        return accounts;
    }

    public Account add(long userId, int number, String name, String type, boolean contra)
            throws SQLException {
        String sql = "INSERT INTO accounts(user_id, account_number, name, type, is_contra) VALUES(?,?,?,?,?)";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, userId);
            statement.setInt(2, number);
            statement.setString(3, name);
            statement.setString(4, type);
            statement.setInt(5, contra ? 1 : 0);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The account could not be added.");
                }
                return new Account(keys.getLong(1), userId, number, name, type, contra);
            }
        } catch (SQLException exception) {
            if (exception.getMessage() != null
                    && exception.getMessage().toLowerCase().contains("unique")) {
                throw new IllegalArgumentException("Account number and name must be unique.");
            }
            throw exception;
        }
    }

    public Account find(long userId, long accountId) throws SQLException {
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, user_id, account_number, name, type, is_contra FROM accounts WHERE user_id = ? AND id = ?")) {
            statement.setLong(1, userId);
            statement.setLong(2, accountId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? map(result) : null;
            }
        }
    }

    private static Account map(ResultSet result) throws SQLException {
        return new Account(result.getLong("id"), result.getLong("user_id"),
                result.getInt("account_number"), result.getString("name"),
                result.getString("type"), result.getInt("is_contra") != 0);
    }
}
