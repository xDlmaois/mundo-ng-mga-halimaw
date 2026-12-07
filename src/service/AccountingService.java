package service;

import data.AccountRepository;
import data.Database;
import data.TransactionRepository;
import model.Account;
import model.Entry;

import java.sql.SQLException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AccountingService {
    public record PostingTotals(long debit, long credit) {
    }

    public record LedgerLine(Entry entry, long balanceCents) {
    }

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final Database database;

    public AccountingService(Database database) {
        this.database = database;
        accounts = new AccountRepository(database);
        transactions = new TransactionRepository(database);
    }

    public void saveBackup(Path destination) throws Exception {
        database.saveBackup(destination);
    }

    public void restoreBackup(Path source) throws Exception {
        database.restoreBackup(source);
    }

    public List<Account> accounts(long userId) throws SQLException {
        return accounts.list(userId);
    }

    public List<Entry> entries(long userId) throws SQLException {
        return transactions.list(userId);
    }

    public void addAccount(long userId, int number, String name, String type, boolean contra)
            throws SQLException {
        if (number <= 0 || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Enter a positive account number and account name.");
        }
        if (!List.of("ASSET", "LIABILITY", "EQUITY", "INCOME", "EXPENSE").contains(type)) {
            throw new IllegalArgumentException("Choose a valid account type.");
        }
        accounts.add(userId, number, name.trim(), type, contra);
    }

    public Entry addEntry(long userId, LocalDate date, String description, long debitAccountId,
                          long creditAccountId, long amountCents, boolean adjustment)
            throws Exception {
        validateEntry(date, description, debitAccountId, creditAccountId, amountCents);
        return transactions.insert(userId, date, description.trim(), debitAccountId,
                creditAccountId, amountCents, adjustment);
    }

    public void updateEntry(long userId, long entryId, LocalDate date, String description,
                            long debitAccountId, long creditAccountId, long amountCents,
                            boolean adjustment) throws Exception {
        validateEntry(date, description, debitAccountId, creditAccountId, amountCents);
        transactions.update(userId, entryId, date, description.trim(), debitAccountId,
                creditAccountId, amountCents, adjustment);
    }

    public void deleteEntry(long userId, long entryId) throws SQLException {
        transactions.delete(userId, entryId);
    }

    public long balance(long userId, Account account, boolean includeAdjustments)
            throws SQLException {
        long balance = 0;
        for (Entry entry : transactions.list(userId)) {
            if (!includeAdjustments && entry.adjustment()) {
                continue;
            }
            if (entry.debitAccountId() == account.id()) {
                balance += account.debitNormal() ? entry.amountCents() : -entry.amountCents();
            } else if (entry.creditAccountId() == account.id()) {
                balance += account.debitNormal() ? -entry.amountCents() : entry.amountCents();
            }
        }
        return balance;
    }

    public PostingTotals postingTotals(long userId, Account account, boolean adjustment)
            throws SQLException {
        long debit = 0;
        long credit = 0;
        for (Entry entry : transactions.list(userId)) {
            if (entry.adjustment() != adjustment) {
                continue;
            }
            if (entry.debitAccountId() == account.id()) {
                debit += entry.amountCents();
            }
            if (entry.creditAccountId() == account.id()) {
                credit += entry.amountCents();
            }
        }
        return new PostingTotals(debit, credit);
    }

    public Map<Long, Long> balances(long userId, boolean includeAdjustments) throws SQLException {
        return calculateBalances(accounts.list(userId), transactions.list(userId), includeAdjustments);
    }

    public Map<Long, PostingTotals> postingTotals(long userId, boolean adjustment)
            throws SQLException {
        List<Entry> allEntries = transactions.list(userId);
        Map<Long, long[]> totals = new HashMap<>();
        for (Entry entry : allEntries) {
            if (entry.adjustment() != adjustment) {
                continue;
            }
            totals.computeIfAbsent(entry.debitAccountId(), ignored -> new long[2])[0] += entry.amountCents();
            totals.computeIfAbsent(entry.creditAccountId(), ignored -> new long[2])[1] += entry.amountCents();
        }
        Map<Long, PostingTotals> result = new HashMap<>();
        for (Account account : accounts.list(userId)) {
            long[] amounts = totals.getOrDefault(account.id(), new long[2]);
            result.put(account.id(), new PostingTotals(amounts[0], amounts[1]));
        }
        return result;
    }

    public List<LedgerLine> ledger(long userId, Account account) throws SQLException {
        long running = 0;
        List<LedgerLine> result = new ArrayList<>();
        for (Entry entry : transactions.list(userId)) {
            if (entry.debitAccountId() == account.id()) {
                running += account.debitNormal() ? entry.amountCents() : -entry.amountCents();
            } else if (entry.creditAccountId() == account.id()) {
                running += account.debitNormal() ? -entry.amountCents() : entry.amountCents();
            } else {
                continue;
            }
            result.add(new LedgerLine(entry, running));
        }
        return result;
    }

    public FinancialSummary financialSummary(long userId) throws SQLException {
        List<Account> userAccounts = accounts.list(userId);
        Map<Long, Long> accountBalances = calculateBalances(userAccounts, transactions.list(userId), true);

        long revenues = 0;
        long expenses = 0;
        long totalAssets = 0;
        long liabilities = 0;
        long otherEquity = 0;
        long capital = 0;
        long drawings = 0;
        for (Account account : userAccounts) {
            long amount = accountBalances.getOrDefault(account.id(), 0L);
            switch (account.type()) {
                case "INCOME" -> revenues += naturalCreditBalance(account, amount);
                case "EXPENSE" -> expenses += naturalDebitBalance(account, amount);
                case "ASSET" -> totalAssets += account.contra()
                        ? naturalCreditBalance(account, amount) * -1
                        : naturalDebitBalance(account, amount);
                case "LIABILITY" -> liabilities += naturalCreditBalance(account, amount);
                case "EQUITY" -> {
                    if (account.number() == 301) {
                        capital = amount;
                    } else if (account.number() == 302) {
                        drawings = amount;
                    } else {
                        otherEquity += naturalCreditBalance(account, amount);
                    }
                }
                default -> throw new IllegalStateException("Unsupported account type: " + account.type());
            }
        }
        long netIncome = revenues - expenses;
        long endingCapital = naturalCreditBalance(findByNumber(userAccounts, 301), capital)
                - naturalDebitBalance(findByNumber(userAccounts, 302), drawings) + netIncome;
        long totalLiabilitiesAndEquity = liabilities + otherEquity + endingCapital;
        return new FinancialSummary(revenues, expenses, netIncome, capital, drawings,
                endingCapital, totalAssets, totalLiabilitiesAndEquity);
    }

    private static Map<Long, Long> calculateBalances(List<Account> accounts, List<Entry> entries,
                                                       boolean includeAdjustments) {
        Map<Long, Account> byId = new HashMap<>();
        Map<Long, Long> balances = new HashMap<>();
        for (Account account : accounts) {
            byId.put(account.id(), account);
            balances.put(account.id(), 0L);
        }
        for (Entry entry : entries) {
            if (!includeAdjustments && entry.adjustment()) {
                continue;
            }
            Account debit = byId.get(entry.debitAccountId());
            Account credit = byId.get(entry.creditAccountId());
            if (debit != null) {
                balances.compute(debit.id(), (ignored, amount) ->
                        amount + (debit.debitNormal() ? entry.amountCents() : -entry.amountCents()));
            }
            if (credit != null) {
                balances.compute(credit.id(), (ignored, amount) ->
                        amount + (credit.debitNormal() ? -entry.amountCents() : entry.amountCents()));
            }
        }
        return balances;
    }

    private static Account findByNumber(List<Account> accounts, int number) {
        return accounts.stream().filter(account -> account.number() == number)
                .findFirst().orElseThrow(() -> new IllegalStateException("Default account is missing: " + number));
    }

    private static long naturalDebitBalance(Account account, long normalBalance) {
        return account.debitNormal() ? normalBalance : -normalBalance;
    }

    private static long naturalCreditBalance(Account account, long normalBalance) {
        return account.debitNormal() ? -normalBalance : normalBalance;
    }

    private static void validateEntry(LocalDate date, String description, long debitAccountId,
                                      long creditAccountId, long amountCents) {
        if (date == null) {
            throw new IllegalArgumentException("Enter a valid date.");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description is required.");
        }
        if (debitAccountId == creditAccountId) {
            throw new IllegalArgumentException("Debit and credit accounts must differ.");
        }
        if (amountCents <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero.");
        }
    }
}
