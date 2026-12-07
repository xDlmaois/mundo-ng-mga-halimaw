package ui;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import model.Account;
import model.Entry;
import model.User;
import service.AccountingService;
import service.FinancialSummary;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public final class MainWindow {
    private static final String[] ADJUSTMENT_PRESETS = {
            "Custom", "Prepaid Insurance Expired", "Prepaid Rent Expired", "Supplies Used",
            "Equipment Depreciation", "Accrued Salaries", "Unearned Revenue Earned"
    };

    private final Stage stage;
    private final User user;
    private final AccountingService service;
    private final Runnable onLogout;
    private final Label status = new Label("Ready.");
    private final Label balanceSheetStatus = new Label();
    private List<Account> accounts = List.of();
    private List<Entry> entries = List.of();
    private Map<Long, Long> unadjustedBalances = Map.of();
    private Map<Long, Long> adjustedBalances = Map.of();
    private Map<Long, AccountingService.PostingTotals> adjustmentTotals = Map.of();

    private final TableView<Entry> transactionsTable = Ui.table();
    private final TableView<Account> accountsTable = Ui.table();
    private final TableView<JournalRow> journalTable = Ui.table();
    private final TableView<AccountingService.LedgerLine> ledgerTable = Ui.table();
    private final TableView<Entry> adjustmentsTable = Ui.table();
    private final TableView<WorksheetRow> worksheetTable = Ui.table();
    private final TableView<ReportRow> assetTable = Ui.table();
    private final TableView<ReportRow> liabilityEquityTable = Ui.table();

    private final TextField transactionDate = Ui.field("YYYY-MM-DD");
    private final TextField transactionDescription = Ui.field("Description");
    private final ComboBox<Account> transactionDebit = new ComboBox<>();
    private final ComboBox<Account> transactionCredit = new ComboBox<>();
    private final TextField transactionAmount = Ui.field("0.00");
    private final TextField transactionSearch = Ui.field("Description, account, or date");

    private final TextField accountNumber = Ui.field("Account No.");
    private final TextField accountName = Ui.field("Account name");
    private final ComboBox<String> accountType = new ComboBox<>();
    private final CheckBox accountContra = new CheckBox("Contra account");

    private final ComboBox<Account> ledgerAccount = new ComboBox<>();

    private final TextField adjustmentDate = Ui.field("YYYY-MM-DD");
    private final ComboBox<String> adjustmentPreset = new ComboBox<>();
    private final TextField adjustmentDescription = Ui.field("Description");
    private final ComboBox<Account> adjustmentDebit = new ComboBox<>();
    private final ComboBox<Account> adjustmentCredit = new ComboBox<>();
    private final TextField adjustmentAmount = Ui.field("0.00");

    public MainWindow(Stage stage, User user, AccountingService service, Runnable onLogout) {
        this.stage = stage;
        this.user = user;
        this.service = service;
        this.onLogout = onLogout;
    }

    public BorderPane createView() {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("app-root");
        Ui.applyTheme(root);
        root.setTop(createHeader());
        TabPane tabs = new TabPane();
        tabs.getStyleClass().add("main-tabs");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(
                tab("New Transaction", newTransactionTab()),
                tab("Transactions", transactionsTab()),
                tab("Accounts", accountsTab()),
                tab("General Journal", journalTab()),
                tab("General Ledger", ledgerTab()),
                tab("Adjustments", adjustmentsTab()),
                tab("Balance Sheet", balanceSheetTab()));
        root.setCenter(tabs);
        status.setPadding(new Insets(9, 18, 12, 18));
        status.getStyleClass().add("status-message");
        BorderPane.setMargin(status, Insets.EMPTY);
        status.setMaxWidth(Double.MAX_VALUE);
        BorderPane statusBar = new BorderPane(status);
        statusBar.getStyleClass().add("status-bar");
        statusBar.setPadding(new Insets(0, 0, 0, 0));
        root.setBottom(statusBar);
        refreshAll();
        return root;
    }

    private Node createHeader() {
        BorderPane header = new BorderPane();
        header.getStyleClass().add("app-header");
        header.setPadding(new Insets(18, 22, 18, 24));
        VBox titleBox = new VBox(4);
        Label title = new Label("GOATED");
        title.getStyleClass().add("header-title");
        Label subtitle = new Label("Double-Entry · General Journal · General Ledger · Accounting Worksheet · Balance Sheet");
        subtitle.getStyleClass().add("header-subtitle");
        Label signedIn = new Label("Logged in as " + user.fullName());
        signedIn.getStyleClass().add("header-user");
        titleBox.getChildren().addAll(title, subtitle, signedIn);
        HBox buttons = new HBox(9);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        Button load = headerButton("⇩  Load");
        Button save = headerButton("⇧  Save");
        Button saveCsv = headerButton("Save CSV");
        Button logout = headerButton("⏻  Logout");
        logout.getStyleClass().add("header-logout");
        buttons.getChildren().addAll(load, save, saveCsv, logout);
        load.setOnAction(event -> restoreBackup());
        save.setOnAction(event -> saveBackup());
        saveCsv.setOnAction(event -> saveCsv());
        logout.setOnAction(event -> {
            if (confirm("Log out of GOATED?")) {
                onLogout.run();
            }
        });
        header.setLeft(titleBox);
        header.setRight(buttons);
        return header;
    }

    private Button headerButton(String text) {
        Button button = Ui.primary(text);
        button.getStyleClass().add("header-button");
        return button;
    }

    private Tab tab(String title, Node content) {
        Tab tab = new Tab(title);
        tab.setContent(content);
        return tab;
    }

    private Node newTransactionTab() {
        transactionDate.setText(LocalDate.now().toString());
        transactionDebit.setMaxWidth(Double.MAX_VALUE);
        transactionCredit.setMaxWidth(Double.MAX_VALUE);
        VBox form = new VBox(11);
        Ui.fieldLabel(form, "Date (YYYY-MM-DD)", transactionDate);
        Ui.fieldLabel(form, "Description", transactionDescription);
        Ui.fieldLabel(form, "Debit Account", transactionDebit);
        Ui.fieldLabel(form, "Credit Account", transactionCredit);
        Ui.fieldLabel(form, "Amount", transactionAmount);
        Button add = Ui.primary("Add Transaction");
        add.setMaxWidth(Double.MAX_VALUE);
        add.setOnAction(event -> createEntry(false));
        form.getChildren().add(add);
        form.setMaxWidth(620);
        return centeredCard(Ui.heading("New Transaction"), form);
    }

    private Node transactionsTab() {
        Label title = Ui.heading("Transaction History");
        Label subtitle = new Label("Search, review, and manage recorded financial entries");
        subtitle.getStyleClass().add("section-subtitle");
        VBox pageTitle = new VBox(5, title, subtitle);
        Button search = Ui.primary("Search");
        Button clear = Ui.secondary("Clear");
        transactionSearch.setPromptText("Search...");
        HBox searchRow = new HBox(9, transactionSearch, search, clear);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(transactionSearch, Priority.ALWAYS);
        transactionSearch.textProperty().addListener((observable, oldValue, newValue) -> refreshTransactions());
        search.setOnAction(event -> refreshTransactions());
        clear.setOnAction(event -> transactionSearch.clear());
        configureTransactionsTable(transactionsTable);
        Button edit = Ui.secondary("Edit Selected");
        Button delete = Ui.danger("Delete Selected");
        Button recompute = Ui.primary("Recompute Balances");
        edit.setOnAction(event -> editSelected(transactionsTable.getSelectionModel().getSelectedItem(), false));
        delete.setOnAction(event -> deleteSelected(transactionsTable.getSelectionModel().getSelectedItem()));
        recompute.setOnAction(event -> {
            if (refreshAll()) {
                showStatus("Balances recomputed.", false);
            }
        });
        HBox actions = new HBox(9, edit, delete, recompute);
        VBox tableCard = Ui.card(transactionsTable, actions);
        VBox.setVgrow(transactionsTable, Priority.ALWAYS);
        HBox toolbar = new HBox(20, pageTitle, new javafx.scene.layout.Region(), searchRow);
        HBox.setHgrow(toolbar.getChildren().get(1), Priority.ALWAYS);
        HBox.setHgrow(searchRow, Priority.ALWAYS);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        VBox page = new VBox(18, toolbar, tableCard);
        page.setPadding(new Insets(22, 24, 24, 24));
        page.getStyleClass().add("page-background");
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("content-scroll");
        return scroll;
    }

    private void configureTransactionsTable(TableView<Entry> table) {
        if (!table.getColumns().isEmpty()) {
            return;
        }
        table.getColumns().addAll(List.of(
                Ui.column("Date", 105, entry -> entry.date().toString()),
                Ui.column("Description", 190, Entry::description),
                Ui.column("Debit Account", 190, Entry::debitLabel),
                Ui.column("Credit Account", 190, Entry::creditLabel),
                Ui.column("Amount", 110, entry -> Ui.money(entry.amountCents()))));
        table.setPrefHeight(480);
    }

    private Node accountsTab() {
        configureAccountsTable();
        accountType.getItems().setAll("ASSET", "LIABILITY", "EQUITY", "INCOME", "EXPENSE");
        accountType.setValue("ASSET");
        HBox form = new HBox(9, accountNumber, accountName, accountType, accountContra);
        form.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(accountName, Priority.ALWAYS);
        Button add = Ui.primary("Add Account");
        add.setOnAction(event -> addAccount());
        return contentCard(Ui.heading("Chart of Accounts"), form, add, accountsTable);
    }

    private void configureAccountsTable() {
        if (!accountsTable.getColumns().isEmpty()) {
            return;
        }
        accountsTable.getColumns().addAll(List.of(
                Ui.column("Account No.", 105, account -> Integer.toString(account.number())),
                Ui.column("Account Name", 260, Account::name),
                Ui.column("Type", 115, account -> account.type() + (account.contra() ? " (CONTRA)" : "")),
                Ui.column("Unadjusted Balance", 155, account ->
                        Ui.money(signedBalance(account, false))),
                Ui.column("Adjusted Balance", 155, account ->
                        Ui.money(signedBalance(account, true)))));
        accountsTable.setPrefHeight(550);
    }

    private Node journalTab() {
        journalTable.getColumns().addAll(List.of(
                Ui.column("Date", 95, JournalRow::date),
                Ui.column("Description", 190, JournalRow::description),
                Ui.column("Account No.", 95, JournalRow::number),
                Ui.column("Account Name", 230, JournalRow::name),
                Ui.column("Entry Type", 100, JournalRow::type),
                Ui.column("Debit", 115, row -> moneyOrBlank(row.debit())),
                Ui.column("Credit", 115, row -> moneyOrBlank(row.credit()))));
        journalTable.setPrefHeight(600);
        return contentCard(Ui.heading("General Journal"), journalTable);
    }

    private Node ledgerTab() {
        ledgerAccount.setPrefWidth(340);
        ledgerAccount.valueProperty().addListener((observable, oldValue, newValue) -> refreshLedger());
        ledgerTable.getColumns().addAll(List.of(
                Ui.column("Date", 95, line -> line.entry().date().toString()),
                Ui.column("Description", 170, line -> line.entry().description()),
                Ui.column("Type", 90, line -> line.entry().adjustment() ? "Adjusting" : "Regular"),
                Ui.column("Debit Account", 155, line -> line.entry().debitLabel()),
                Ui.column("Credit Account", 155, line -> line.entry().creditLabel()),
                Ui.column("Amount", 100, line -> Ui.money(line.entry().amountCents())),
                Ui.column("Balance", 110, line -> Ui.money(line.balanceCents()))));
        ledgerTable.setPrefHeight(570);
        HBox selection = new HBox(10, new Label("Select Account"), ledgerAccount);
        selection.setAlignment(Pos.CENTER_LEFT);
        return contentCard(Ui.heading("General Ledger"), selection, ledgerTable);
    }

    private Node adjustmentsTab() {
        adjustmentDate.setText(LocalDate.now().toString());
        adjustmentPreset.getItems().setAll(ADJUSTMENT_PRESETS);
        adjustmentPreset.setValue(ADJUSTMENT_PRESETS[0]);
        adjustmentPreset.valueProperty().addListener((observable, oldValue, value) -> applyPreset(value));
        adjustmentDebit.setMaxWidth(Double.MAX_VALUE);
        adjustmentCredit.setMaxWidth(Double.MAX_VALUE);
        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(8);
        form.add(fieldGroup("Date (YYYY-MM-DD)", adjustmentDate), 0, 0);
        form.add(fieldGroup("Adjustment Preset", adjustmentPreset), 1, 0);
        form.add(fieldGroup("Description", adjustmentDescription), 0, 1, 2, 1);
        form.add(fieldGroup("Debit Account", adjustmentDebit), 0, 2);
        form.add(fieldGroup("Credit Account", adjustmentCredit), 1, 2);
        form.add(fieldGroup("Amount", adjustmentAmount), 0, 3);
        Button add = Ui.primary("Add Adjusting Entry");
        add.setOnAction(event -> createEntry(true));
        VBox formCard = Ui.card(Ui.heading("New Adjusting Entry"), form, add);
        configureTransactionsTable(adjustmentsTable);
        Button edit = Ui.secondary("Edit Selected");
        Button delete = Ui.danger("Delete Selected");
        edit.setOnAction(event -> editSelected(adjustmentsTable.getSelectionModel().getSelectedItem(), true));
        delete.setOnAction(event -> deleteSelected(adjustmentsTable.getSelectionModel().getSelectedItem()));
        HBox actions = new HBox(9, edit, delete);
        adjustmentsTable.setPrefHeight(300);
        return contentCard(Ui.heading("Adjustments"), formCard, adjustmentsTable, actions,
                worksheetSection());
    }

    private VBox fieldGroup(String label, Node field) {
        VBox group = new VBox(5);
        Ui.fieldLabel(group, label, field);
        return group;
    }

    private Node centeredCard(Node... nodes) {
        VBox card = Ui.card(nodes);
        card.setMaxWidth(760);
        VBox wrapper = new VBox(card);
        wrapper.setAlignment(Pos.TOP_CENTER);
        wrapper.setPadding(new Insets(24));
        wrapper.getStyleClass().add("page-background");
        return wrapper;
    }

    private Node contentCard(Node... nodes) {
        VBox card = Ui.card(nodes);
        ScrollPane scroll = new ScrollPane(card);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("content-scroll");
        scroll.setPadding(new Insets(8));
        return scroll;
    }

    private boolean refreshAll() {
        try {
            accounts = service.accounts(user.id());
            entries = service.entries(user.id());
            unadjustedBalances = service.balances(user.id(), false);
            adjustedBalances = service.balances(user.id(), true);
            adjustmentTotals = service.postingTotals(user.id(), true);
            populateAccountChoices();
            refreshTransactions();
            refreshAccounts();
            refreshJournal();
            if (!refreshLedger()) {
                return false;
            }
            refreshAdjustments();
            refreshReports();
            return true;
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
            return false;
        }
    }

    private void populateAccountChoices() {
        transactionDebit.getItems().setAll(accounts);
        transactionCredit.getItems().setAll(accounts);
        adjustmentDebit.getItems().setAll(accounts);
        adjustmentCredit.getItems().setAll(accounts);
        Account selectedLedger = ledgerAccount.getValue();
        ledgerAccount.getItems().setAll(accounts);
        if (selectedLedger != null) {
            accounts.stream().filter(account -> account.id() == selectedLedger.id())
                    .findFirst().ifPresent(ledgerAccount::setValue);
        }
    }

    private void refreshTransactions() {
        String query = transactionSearch.getText() == null
                ? "" : transactionSearch.getText().trim().toLowerCase(Locale.ROOT);
        transactionsTable.setItems(FXCollections.observableArrayList(entries.stream()
                .filter(entry -> !entry.adjustment())
                .filter(entry -> query.isEmpty() || searchable(entry).contains(query))
                .toList()));
    }

    private String searchable(Entry entry) {
        return (entry.date() + " " + entry.description() + " "
                + entry.debitNumber() + " " + entry.debitName() + " "
                + entry.creditNumber() + " " + entry.creditName()).toLowerCase(Locale.ROOT);
    }

    private void refreshAccounts() {
        accountsTable.setItems(FXCollections.observableArrayList(accounts));
    }

    private void refreshJournal() {
        List<JournalRow> rows = new ArrayList<>();
        for (Entry entry : entries) {
            String type = entry.adjustment() ? "Adjusting" : "Regular";
            rows.add(new JournalRow(entry.date().toString(), entry.description(),
                    Integer.toString(entry.debitNumber()), entry.debitName(), type,
                    Ui.money(entry.amountCents()), ""));
            rows.add(new JournalRow("", "", "    " + entry.creditNumber(),
                    "    " + entry.creditName(), "", "", Ui.money(entry.amountCents())));
        }
        journalTable.setItems(FXCollections.observableArrayList(rows));
    }

    private boolean refreshLedger() {
        Account account = ledgerAccount.getValue();
        if (account == null) {
            ledgerTable.getItems().clear();
            return true;
        }
        try {
            ledgerTable.setItems(FXCollections.observableArrayList(service.ledger(user.id(), account)));
            return true;
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
            return false;
        }
    }

    private void refreshAdjustments() {
        adjustmentsTable.setItems(FXCollections.observableArrayList(entries.stream()
                .filter(Entry::adjustment).toList()));
    }

    private long signedBalance(Account account, boolean adjusted) {
        return (adjusted ? adjustedBalances : unadjustedBalances).getOrDefault(account.id(), 0L);
    }

    private void createEntry(boolean adjustment) {
        try {
            String dateText = adjustment ? adjustmentDate.getText() : transactionDate.getText();
            String description = adjustment ? adjustmentDescription.getText() : transactionDescription.getText();
            Account debit = adjustment ? adjustmentDebit.getValue() : transactionDebit.getValue();
            Account credit = adjustment ? adjustmentCredit.getValue() : transactionCredit.getValue();
            String amountText = adjustment ? adjustmentAmount.getText() : transactionAmount.getText();
            if (debit == null || credit == null) {
                throw new IllegalArgumentException("Choose both debit and credit accounts.");
            }
            LocalDate date = parseDate(dateText);
            long amount = Ui.cents(amountText);
            service.addEntry(user.id(), date, description, debit.id(), credit.id(), amount, adjustment);
            if (adjustment) {
                adjustmentDescription.clear();
                adjustmentAmount.clear();
                adjustmentDate.setText(LocalDate.now().toString());
            } else {
                transactionDescription.clear();
                transactionAmount.clear();
                transactionDate.setText(LocalDate.now().toString());
            }
            if (refreshAll()) {
                showStatus(adjustment ? "Adjusting entry added." : "Transaction added.", false);
            }
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
        }
    }

    private void addAccount() {
        try {
            int number = Integer.parseInt(accountNumber.getText().trim());
            service.addAccount(user.id(), number, accountName.getText(),
                    accountType.getValue(), accountContra.isSelected());
            accountNumber.clear();
            accountName.clear();
            accountContra.setSelected(false);
            if (refreshAll()) {
                showStatus("Account added.", false);
            }
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
        }
    }

    private void editSelected(Entry entry, boolean adjustment) {
        if (entry == null) {
            showStatus("Select an entry first.", true);
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle(adjustment ? "Edit Adjusting Entry" : "Edit Transaction");
        dialog.getDialogPane().getButtonTypes().addAll(
                new ButtonType("Save", ButtonBar.ButtonData.OK_DONE), ButtonType.CANCEL);
        TextField date = Ui.field("YYYY-MM-DD");
        date.setText(entry.date().toString());
        TextField description = Ui.field("Description");
        description.setText(entry.description());
        ComboBox<Account> debit = new ComboBox<>(FXCollections.observableArrayList(accounts));
        ComboBox<Account> credit = new ComboBox<>(FXCollections.observableArrayList(accounts));
        debit.setValue(findAccount(entry.debitAccountId()));
        credit.setValue(findAccount(entry.creditAccountId()));
        TextField amount = Ui.field("Amount");
        amount.setText(BigDecimal.valueOf(entry.amountCents(), 2).toPlainString());
        VBox form = new VBox(8);
        Ui.fieldLabel(form, "Date", date);
        Ui.fieldLabel(form, "Description", description);
        Ui.fieldLabel(form, "Debit Account", debit);
        Ui.fieldLabel(form, "Credit Account", credit);
        Ui.fieldLabel(form, "Amount", amount);
        dialog.getDialogPane().setContent(form);
        dialog.showAndWait().ifPresent(result -> {
            if (result.getButtonData() != ButtonBar.ButtonData.OK_DONE) {
                return;
            }
            if (!confirm("Save changes to this entry?")) {
                return;
            }
            try {
                if (debit.getValue() == null || credit.getValue() == null) {
                    throw new IllegalArgumentException("Choose both debit and credit accounts.");
                }
                service.updateEntry(user.id(), entry.id(), parseDate(date.getText()),
                        description.getText(), debit.getValue().id(), credit.getValue().id(),
                        Ui.cents(amount.getText()), adjustment);
                if (refreshAll()) {
                    showStatus(adjustment ? "Adjusting entry updated." : "Transaction updated.", false);
                }
            } catch (Exception exception) {
                showStatus(errorMessage(exception), true);
            }
        });
    }

    private void deleteSelected(Entry entry) {
        if (entry == null) {
            showStatus("Select an entry first.", true);
            return;
        }
        if (!confirm("Delete \"" + entry.description() + "\"? This cannot be undone.")) {
            return;
        }
        try {
            service.deleteEntry(user.id(), entry.id());
            if (refreshAll()) {
                showStatus(entry.adjustment() ? "Adjusting entry deleted." : "Transaction deleted.", false);
            }
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
        }
    }

    private void applyPreset(String preset) {
        if (preset == null || preset.equals("Custom") || accounts.isEmpty()) {
            return;
        }
        adjustmentDescription.setText(preset);
        int debitNumber;
        int creditNumber;
        switch (preset) {
            case "Prepaid Insurance Expired" -> {
                debitNumber = 509;
                creditNumber = 104;
            }
            case "Prepaid Rent Expired" -> {
                debitNumber = 507;
                creditNumber = 105;
            }
            case "Supplies Used" -> {
                debitNumber = 510;
                creditNumber = 103;
            }
            case "Equipment Depreciation" -> {
                debitNumber = 511;
                creditNumber = 107;
            }
            case "Accrued Salaries" -> {
                debitNumber = 503;
                creditNumber = 204;
            }
            case "Unearned Revenue Earned" -> {
                debitNumber = 202;
                creditNumber = 401;
            }
            default -> {
                return;
            }
        }
        adjustmentDebit.setValue(findNumber(debitNumber));
        adjustmentCredit.setValue(findNumber(creditNumber));
    }

    private Account findNumber(int number) {
        return accounts.stream().filter(account -> account.number() == number)
                .findFirst().orElse(null);
    }

    private Account findAccount(long id) {
        return accounts.stream().filter(account -> account.id() == id).findFirst().orElse(null);
    }

    private static LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException | NullPointerException exception) {
            throw new IllegalArgumentException("Date must use the valid YYYY-MM-DD format.");
        }
    }

    private boolean confirm(String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message,
                ButtonType.YES, ButtonType.NO);
        alert.initOwner(stage);
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    private void showStatus(String message, boolean error) {
        status.setText(message);
        status.setTextFill(Color.web(error ? "#B91C1C" : "#15803D"));
    }

    private static String errorMessage(Exception exception) {
        return exception.getMessage() == null ? "The operation could not be completed." : exception.getMessage();
    }

    private static String moneyOrBlank(String value) {
        return value.isEmpty() ? "" : value;
    }

    private static void printNode(Node node, Consumer<String> result) {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            result.accept("No printer is available.");
            return;
        }
        if (!job.showPrintDialog(node.getScene().getWindow())) {
            return;
        }
        if (job.printPage(node)) {
            job.endJob();
            result.accept("Print job sent. Choose a PDF printer to export to PDF.");
        } else {
            result.accept("The print job could not be completed.");
        }
    }

    private void saveBackup() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Accounting Database Backup");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SQLite database", "*.db"));
        chooser.setInitialFileName("accounting-backup.db");
        File file = chooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }
        try {
            service.saveBackup(file.toPath());
            showStatus("Database backup saved.", false);
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
        }
    }

    private void saveCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Transactions as CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        chooser.setInitialFileName("transactions.csv");
        File file = chooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }
        try {
            CsvExport.write(file.toPath(), transactionsTable.getItems());
            showStatus("Transactions exported to CSV.", false);
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
        }
    }

    private void restoreBackup() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Load Accounting Database Backup");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SQLite database", "*.db"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) {
            return;
        }
        if (!confirm("Restore this backup? It replaces the local database for all users.")) {
            return;
        }
        try {
            service.restoreBackup(file.toPath());
            if (refreshAll()) {
                showStatus("Database backup loaded.", false);
            }
        } catch (Exception exception) {
            showStatus(errorMessage(exception), true);
        }
    }

    private static WorksheetRow worksheetRow(String line, String number, String name,
            long tbDr, long tbCr, long adjDr, long adjCr, long atbDr, long atbCr,
            long isDr, long isCr, long oeDr, long oeCr, long bsDr, long bsCr) {
        return new WorksheetRow(line, number, name, tbDr, tbCr, adjDr, adjCr, atbDr,
                atbCr, isDr, isCr, oeDr, oeCr, bsDr, bsCr);
    }

    private record JournalRow(String date, String description, String number, String name,
                              String type, String debit, String credit) {
    }

    private record WorksheetRow(String line, String number, String name,
                                long tbDr, long tbCr, long adjDr, long adjCr,
                                long atbDr, long atbCr, long isDr, long isCr,
                                long oeDr, long oeCr, long bsDr, long bsCr) {
    }

    private record ReportRow(String section, String number, String name, long amountCents) {
    }

    private Node worksheetSection() {
        configureWorksheetTable();
        Label checks = new Label();
        checks.setWrapText(true);
        Button print = Ui.primary("Print / Export PDF");
        VBox card = Ui.card();
        HBox heading = new HBox(12, Ui.heading("Accounting Worksheet"), new javafx.scene.layout.Region(), print);
        HBox.setHgrow(heading.getChildren().get(1), Priority.ALWAYS);
        heading.setAlignment(Pos.CENTER_LEFT);
        print.setOnAction(event -> printNode(card,
                message -> showStatus(message, message.startsWith("No ") || message.startsWith("The "))));
        card.getChildren().addAll(heading, checks, worksheetTable);
        card.setPadding(new Insets(18));
        worksheetTable.setPrefHeight(560);
        worksheetTable.setRowFactory(view -> new TableRow<>() {
            @Override
            protected void updateItem(WorksheetRow item, boolean empty) {
                super.updateItem(item, empty);
                boolean summary = !empty && item != null
                        && List.of("TOTAL", "NET INCOME", "ENDING OWNER'S CAPITAL", "GRAND TOTAL")
                        .contains(item.name());
                setStyle(summary ? "-fx-font-weight: bold; -fx-background-color: #F1F5F9;" : "");
            }
        });
        worksheetTable.setUserData(checks);
        return card;
    }

    private void configureWorksheetTable() {
        TableColumn<WorksheetRow, String> line = Ui.column("Line No.", 65, WorksheetRow::line);
        TableColumn<WorksheetRow, String> number = Ui.column("Account No.", 90, WorksheetRow::number);
        TableColumn<WorksheetRow, String> name = Ui.column("Account Name", 210, WorksheetRow::name);
        worksheetTable.getColumns().addAll(List.of(line, number, name,
                worksheetGroup("Trial Balance", WorksheetRow::tbDr, WorksheetRow::tbCr),
                worksheetGroup("Adjustments", WorksheetRow::adjDr, WorksheetRow::adjCr),
                worksheetGroup("Adjusted Trial Balance", WorksheetRow::atbDr, WorksheetRow::atbCr),
                worksheetGroup("Income Statement", WorksheetRow::isDr, WorksheetRow::isCr),
                worksheetGroup("Owner's Equity", WorksheetRow::oeDr, WorksheetRow::oeCr),
                worksheetGroup("Balance Sheet", WorksheetRow::bsDr, WorksheetRow::bsCr)));
    }

    private TableColumn<WorksheetRow, String> worksheetGroup(String title,
            java.util.function.ToLongFunction<WorksheetRow> debit,
            java.util.function.ToLongFunction<WorksheetRow> credit) {
        TableColumn<WorksheetRow, String> group = new TableColumn<>(title);
        group.getColumns().addAll(List.of(
                Ui.column("DR", 82, row -> moneyOrBlank(debit.applyAsLong(row) == 0
                        ? "" : Ui.money(debit.applyAsLong(row)))),
                Ui.column("CR", 82, row -> moneyOrBlank(credit.applyAsLong(row) == 0
                        ? "" : Ui.money(credit.applyAsLong(row))))));
        return group;
    }

    private Node balanceSheetTab() {
        configureBalanceTable(assetTable);
        configureBalanceTable(liabilityEquityTable);
        Button print = Ui.primary("Print / Export PDF");
        VBox card = Ui.card();
        HBox heading = reportHeading("Balance Sheet", print);
        HBox columns = new HBox(18, assetTable, liabilityEquityTable);
        HBox.setHgrow(assetTable, Priority.ALWAYS);
        HBox.setHgrow(liabilityEquityTable, Priority.ALWAYS);
        print.setOnAction(event -> printNode(card,
                message -> showStatus(message, message.startsWith("No ") || message.startsWith("The "))));
        card.getChildren().addAll(heading, balanceSheetStatus, columns);
        assetTable.setPrefHeight(500);
        liabilityEquityTable.setPrefHeight(500);
        return contentCard(card);
    }

    private HBox reportHeading(String title, Button print) {
        HBox heading = new HBox(12, Ui.heading(title), new javafx.scene.layout.Region(), print);
        HBox.setHgrow(heading.getChildren().get(1), Priority.ALWAYS);
        heading.setAlignment(Pos.CENTER_LEFT);
        return heading;
    }

    private void configureBalanceTable(TableView<ReportRow> table) {
        table.getColumns().setAll(List.of(
                Ui.column("Account No.", 105, ReportRow::number),
                Ui.column("Account Name", 220, ReportRow::name),
                Ui.column("Amount", 125, row -> Ui.money(row.amountCents()))));
        highlightReportTotals(table);
    }

    private void highlightReportTotals(TableView<ReportRow> table) {
        table.setRowFactory(view -> new TableRow<>() {
            @Override
            protected void updateItem(ReportRow item, boolean empty) {
                super.updateItem(item, empty);
                boolean total = !empty && item != null
                        && ("TOTAL".equals(item.section()) || "Ending".equals(item.section()));
                setStyle(total ? "-fx-font-weight: bold; -fx-background-color: #F1F5F9;" : "");
            }
        });
    }

    private void refreshReports() throws Exception {
        FinancialSummary summary = service.financialSummary(user.id());
        List<WorksheetRow> worksheetRows = new ArrayList<>();
        long[] totals = new long[12];
        int lineNumber = 1;
        long revenues = 0;
        long expenses = 0;
        long assets = 0;
        List<ReportRow> assetRows = new ArrayList<>();
        List<ReportRow> liabilityRows = new ArrayList<>();

        for (Account account : accounts) {
            long unadjusted = unadjustedBalances.getOrDefault(account.id(), 0L);
            long adjusted = adjustedBalances.getOrDefault(account.id(), 0L);
            AccountingService.PostingTotals adjustment = adjustmentTotals.getOrDefault(account.id(),
                    new AccountingService.PostingTotals(0, 0));
            long tbDr = debitSide(account, unadjusted);
            long tbCr = creditSide(account, unadjusted);
            long atbDr = debitSide(account, adjusted);
            long atbCr = creditSide(account, adjusted);
            long isDr = 0, isCr = 0, oeDr = 0, oeCr = 0, bsDr = 0, bsCr = 0;

            if (account.type().equals("INCOME")) {
                isDr = debitSide(account, adjusted);
                isCr = creditSide(account, adjusted);
                long amount = naturalCredit(account, adjusted);
                if (amount != 0) {
                    revenues += amount;
                }
            } else if (account.type().equals("EXPENSE")) {
                isDr = debitSide(account, adjusted);
                isCr = creditSide(account, adjusted);
                long amount = naturalDebit(account, adjusted);
                if (amount != 0) {
                    expenses += amount;
                }
            } else if (account.type().equals("EQUITY")) {
                if (account.number() == 301 || account.number() == 302) {
                    oeDr = debitSide(account, adjusted);
                    oeCr = creditSide(account, adjusted);
                } else {
                    oeDr = debitSide(account, adjusted);
                    oeCr = creditSide(account, adjusted);
                }
            }

            if (account.type().equals("ASSET")) {
                bsDr = debitSide(account, adjusted);
                bsCr = creditSide(account, adjusted);
                long amount = account.contra() ? -naturalCredit(account, adjusted)
                        : naturalDebit(account, adjusted);
                if (amount != 0) {
                    assets += amount;
                    assetRows.add(new ReportRow("", Integer.toString(account.number()),
                            account.name() + (account.contra() ? " (contra)" : ""), amount));
                }
            } else if (account.type().equals("LIABILITY")) {
                bsDr = debitSide(account, adjusted);
                bsCr = creditSide(account, adjusted);
                long amount = naturalCredit(account, adjusted);
                if (amount != 0) {
                    liabilityRows.add(new ReportRow("", Integer.toString(account.number()),
                            account.name(), amount));
                }
            } else if (account.type().equals("EQUITY")
                    && account.number() != 301 && account.number() != 302) {
                bsDr = debitSide(account, adjusted);
                bsCr = creditSide(account, adjusted);
                long amount = naturalCredit(account, adjusted);
                if (amount != 0) {
                    liabilityRows.add(new ReportRow("", Integer.toString(account.number()),
                            account.name(), amount));
                }
            }

            long[] values = {tbDr, tbCr, adjustment.debit(), adjustment.credit(), atbDr, atbCr,
                    isDr, isCr, oeDr, oeCr, bsDr, bsCr};
            for (int i = 0; i < values.length; i++) {
                totals[i] += values[i];
            }
            worksheetRows.add(worksheetRow(Integer.toString(lineNumber++),
                    Integer.toString(account.number()), account.name(), tbDr, tbCr,
                    adjustment.debit(), adjustment.credit(), atbDr, atbCr,
                    isDr, isCr, oeDr, oeCr, bsDr, bsCr));
        }

        long netIncome = revenues - expenses;
        long capital = 0;
        long drawings = 0;
        long otherEquity = 0;
        for (Account account : accounts) {
            if (!account.type().equals("EQUITY")) {
                continue;
            }
            long balance = adjustedBalances.getOrDefault(account.id(), 0L);
            if (account.number() == 301) {
                capital = naturalCredit(account, balance);
            } else if (account.number() == 302) {
                drawings = naturalDebit(account, balance);
            } else {
                otherEquity += naturalCredit(account, balance);
            }
        }
        long endingCapital = capital - drawings + otherEquity + netIncome;

        worksheetRows.add(worksheetRow("", "", "TOTAL", totals[0], totals[1],
                totals[2], totals[3], totals[4], totals[5], totals[6], totals[7],
                totals[8], totals[9], totals[10], totals[11]));
        worksheetRows.add(worksheetRow("", "", "NET INCOME", 0, 0, 0, 0, 0, 0,
                Math.max(netIncome, 0), Math.max(-netIncome, 0), Math.max(-netIncome, 0),
                Math.max(netIncome, 0), 0, 0));
        worksheetRows.add(worksheetRow("", "", "ENDING OWNER'S CAPITAL", 0, 0, 0, 0,
                0, 0, 0, 0, Math.max(endingCapital, 0), Math.max(-endingCapital, 0),
                Math.max(-endingCapital, 0), Math.max(endingCapital, 0)));

        long[] grand = totals.clone();
        grand[6] += Math.max(netIncome, 0);
        grand[7] += Math.max(-netIncome, 0);
        grand[8] += Math.max(-netIncome, 0) + Math.max(endingCapital, 0);
        grand[9] += Math.max(netIncome, 0) + Math.max(-endingCapital, 0);
        grand[10] += Math.max(-endingCapital, 0);
        grand[11] += Math.max(endingCapital, 0);
        worksheetRows.add(worksheetRow("", "", "GRAND TOTAL", grand[0], grand[1],
                grand[2], grand[3], grand[4], grand[5], grand[6], grand[7],
                grand[8], grand[9], grand[10], grand[11]));
        worksheetTable.setItems(FXCollections.observableArrayList(worksheetRows));
        Label worksheetChecks = (Label) worksheetTable.getUserData();
        if (worksheetChecks != null) {
            boolean tbBalanced = totals[0] == totals[1];
            boolean adjustmentsBalanced = totals[2] == totals[3];
            boolean adjustedBalanced = totals[4] == totals[5];
            boolean grandBalanced = grand[6] == grand[7] && grand[8] == grand[9]
                    && grand[10] == grand[11];
            worksheetChecks.setText(indicator("Trial Balance", tbBalanced) + "     "
                    + indicator("Adjustments", adjustmentsBalanced) + "     "
                    + indicator("Adjusted Trial Balance", adjustedBalanced) + "     "
                    + indicator("Grand Totals", grandBalanced));
            worksheetChecks.setTextFill(Color.web(tbBalanced && adjustmentsBalanced
                    && adjustedBalanced && grandBalanced ? "#15803D" : "#B91C1C"));
        }

        assetRows.add(new ReportRow("TOTAL", "", "Total Assets", assets));
        assetTable.setItems(FXCollections.observableArrayList(assetRows));
        liabilityRows.add(new ReportRow("Ending", "", "Owner's Capital", endingCapital));
        liabilityRows.add(new ReportRow("TOTAL", "", "Total Liabilities & Equity",
                summary.totalLiabilitiesAndEquity()));
        liabilityEquityTable.setItems(FXCollections.observableArrayList(liabilityRows));
        balanceSheetStatus.setText(indicator("Balance Sheet", summary.balanced()));
        balanceSheetStatus.setTextFill(Color.web(summary.balanced() ? "#15803D" : "#B91C1C"));
    }

    private static String indicator(String title, boolean balanced) {
        return title + ": " + (balanced ? "Balanced ✔" : "Not balanced ✘");
    }

    private static long debitSide(Account account, long normalBalance) {
        return account.debitNormal() ? Math.max(normalBalance, 0) : Math.max(-normalBalance, 0);
    }

    private static long creditSide(Account account, long normalBalance) {
        return account.debitNormal() ? Math.max(-normalBalance, 0) : Math.max(normalBalance, 0);
    }

    private static long naturalDebit(Account account, long normalBalance) {
        return account.debitNormal() ? normalBalance : -normalBalance;
    }

    private static long naturalCredit(Account account, long normalBalance) {
        return account.debitNormal() ? -normalBalance : normalBalance;
    }
}
