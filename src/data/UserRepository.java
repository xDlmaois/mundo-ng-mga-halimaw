package data;

import model.User;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;

public final class UserRepository {
    private static final int ITERATIONS = 210_000;
    private static final int HASH_BITS = 256;
    private final Database database;
    private final SecureRandom random = new SecureRandom();

    public UserRepository(Database database) {
        this.database = database;
    }

    public User register(String fullName, String username, char[] password) throws Exception {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        byte[] hash = derive(password, salt);
        String sql = "INSERT INTO users(full_name, username, password_hash, salt) VALUES(?,?,?,?)";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql,
                     PreparedStatement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, fullName);
            statement.setString(2, username);
            statement.setString(3, Base64.getEncoder().encodeToString(hash));
            statement.setString(4, Base64.getEncoder().encodeToString(salt));
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The user account could not be created.");
                }
                return new User(keys.getLong(1), fullName, username);
            }
        } catch (SQLException exception) {
            if (exception.getMessage() != null
                    && exception.getMessage().toLowerCase().contains("unique")) {
                throw new IllegalArgumentException("That username is already in use.");
            }
            throw exception;
        }
    }

    public User authenticate(String username, char[] password) throws Exception {
        String sql = "SELECT id, full_name, username, password_hash, salt FROM users WHERE username = ?";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return null;
                }
                byte[] expected = Base64.getDecoder().decode(result.getString("password_hash"));
                byte[] salt = Base64.getDecoder().decode(result.getString("salt"));
                byte[] actual = derive(password, salt);
                if (!MessageDigest.isEqual(expected, actual)) {
                    return null;
                }
                return new User(result.getLong("id"), result.getString("full_name"),
                        result.getString("username"));
            }
        }
    }

    public boolean usernameExists(String username) throws SQLException {
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 1 FROM users WHERE username = ?")) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static byte[] derive(char[] password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
