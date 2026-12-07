package service;

import data.AccountRepository;
import data.Database;
import data.UserRepository;
import model.User;

public final class AuthService {
    private final UserRepository users;
    private final AccountRepository accounts;

    public AuthService(Database database) {
        users = new UserRepository(database);
        accounts = new AccountRepository(database);
    }

    public User register(String fullName, String username, char[] password, char[] confirmation)
            throws Exception {
        String cleanName = fullName == null ? "" : fullName.trim();
        String cleanUsername = username == null ? "" : username.trim();
        if (cleanName.isEmpty() || cleanUsername.isEmpty() || password.length == 0
                || confirmation.length == 0) {
            throw new IllegalArgumentException("Complete every field.");
        }
        if (password.length < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters.");
        }
        if (!java.util.Arrays.equals(password, confirmation)) {
            throw new IllegalArgumentException("Passwords do not match.");
        }
        User user = users.register(cleanName, cleanUsername, password);
        accounts.seed(user.id());
        return user;
    }

    public User login(String username, char[] password) throws Exception {
        if (username == null || username.isBlank() || password.length == 0) {
            return null;
        }
        User user = users.authenticate(username.trim(), password);
        if (user != null) {
            accounts.seed(user.id());
        }
        return user;
    }
}
