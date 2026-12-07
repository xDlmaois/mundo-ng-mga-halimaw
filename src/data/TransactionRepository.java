package data;

import model.Entry;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class TransactionRepository {
    private static final String SELECT = """
            SELECT t.id, t.user_id, t.date, t.description, t.debit_account_id,
                   da.account_number AS debit_number, da.name AS debit_name,
                   t.credit_account_id, ca.account_number AS credit_number,
                   ca.name AS credit_name, t.amount, t.is_adjustment
            FROM transactions t
            JOIN accounts da ON da.id = t.debit_account_id AND da.user_id = t.user_id
            JOIN accounts ca ON ca.id = t.credit_account_id AND ca.user_id = t.user_id
            """;

    private final Database database;

    public TransactionRepository(Database database) {
        this.database = database;
    }

    public List<Entry> list(long userId) throws SQLException {
        List<Entry> entries = new ArrayList<>();
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(
                     SELECT + " WHERE t.user_id = ? ORDER BY t.date, t.id")) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    entries.add(map(result));
                }
            }
        }
        return entries;
    }

    public Entry insert(long userId, LocalDate date, String description, long debitAccountId,
                        long creditAccountId, long amountCents, boolean adjustment) throws SQLException {
        String sql = """
                INSERT INTO transactions(user_id, date, description, debit_account_id,
                    credit_account_id, amount, is_adjustment)
                SELECT ?, ?, ?, debit.id, credit.id, ?, ?
                FROM accounts debit, accounts credit
                WHERE debit.id = ? AND debit.user_id = ?
                  AND credit.id = ? AND credit.user_id = ?
                """;
        long entryId;
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, userId, date, description, debitAccountId, creditAccountId,
                    amountCents, adjustment);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("Choose accounts that belong to your account.");
            }
            try (PreparedStatement lastId = connection.prepareStatement("SELECT last_insert_rowid()");
                 ResultSet result = lastId.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("The transaction was saved but could not be reloaded.");
                }
                entryId = result.getLong(1);
            }
        }
        return findById(userId, entryId);
    }

    public void update(long userId, long entryId, LocalDate date, String description,
                       long debitAccountId, long creditAccountId, long amountCents,
                       boolean adjustment) throws SQLException {
        String sql = """
                UPDATE transactions SET date = ?, description = ?,
                    debit_account_id = (SELECT id FROM accounts WHERE id = ? AND user_id = ?),
                    credit_account_id = (SELECT id FROM accounts WHERE id = ? AND user_id = ?),
                    amount = ?, is_adjustment = ?
                WHERE id = ? AND user_id = ?
                  AND EXISTS (SELECT 1 FROM accounts WHERE id = ? AND user_id = ?)
                  AND EXISTS (SELECT 1 FROM accounts WHERE id = ? AND user_id = ?)
                """;
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, date.toString());
            statement.setString(2, description);
            statement.setLong(3, debitAccountId);
            statement.setLong(4, userId);
            statement.setLong(5, creditAccountId);
            statement.setLong(6, userId);
            statement.setLong(7, amountCents);
            statement.setInt(8, adjustment ? 1 : 0);
            statement.setLong(9, entryId);
            statement.setLong(10, userId);
            statement.setLong(11, debitAccountId);
            statement.setLong(12, userId);
            statement.setLong(13, creditAccountId);
            statement.setLong(14, userId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("The entry could not be updated.");
            }
        }
    }

    public void delete(long userId, long entryId) throws SQLException {
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM transactions WHERE user_id = ? AND id = ?")) {
            statement.setLong(1, userId);
            statement.setLong(2, entryId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("The entry could not be deleted.");
            }
        }
    }

    private Entry findById(long userId, long entryId) throws SQLException {
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(
                     SELECT + " WHERE t.user_id = ? AND t.id = ?")) {
            statement.setLong(1, userId);
            statement.setLong(2, entryId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("The transaction was saved but could not be reloaded.");
                }
                return map(result);
            }
        }
    }

    private static void bind(PreparedStatement statement, long userId, LocalDate date,
                             String description, long debitAccountId, long creditAccountId,
                             long amount, boolean adjustment) throws SQLException {
        statement.setLong(1, userId);
        statement.setString(2, date.toString());
        statement.setString(3, description);
        statement.setLong(4, amount);
        statement.setInt(5, adjustment ? 1 : 0);
        statement.setLong(6, debitAccountId);
        statement.setLong(7, userId);
        statement.setLong(8, creditAccountId);
        statement.setLong(9, userId);
    }

    private static Entry map(ResultSet result) throws SQLException {
        return new Entry(result.getLong("id"), result.getLong("user_id"),
                LocalDate.parse(result.getString("date")), result.getString("description"),
                result.getLong("debit_account_id"), result.getInt("debit_number"),
                result.getString("debit_name"), result.getLong("credit_account_id"),
                result.getInt("credit_number"), result.getString("credit_name"),
                result.getLong("amount"), result.getInt("is_adjustment") != 0);
    }
}
