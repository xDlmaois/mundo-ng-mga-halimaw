# GOATED

A Java 25+ desktop bookkeeping application using JavaFX, Maven, SQLite, and
JDBC. Its seven tabs provide per-user accounts, double-entry transactions and
adjusting entries, a general journal and ledger, a unified accounting worksheet,
and a balance sheet.

## Requirements

- JDK 25 or newer
- Maven 3.8 or newer
- Internet access on the first Maven build so Maven can download dependencies

JavaFX and SQLite are Maven dependencies; no separate database server or
JavaFX installation is needed.

## Project structure

```text
Acctg21/
├── pom.xml
├── README.md
├── src/
│   ├── Main.java
│   ├── data/
│   │   ├── Database.java
│   │   ├── AccountRepository.java
│   │   ├── TransactionRepository.java
│   │   └── UserRepository.java
│   ├── model/
│   │   ├── Account.java
│   │   ├── Entry.java
│   │   └── User.java
│   ├── service/
│   │   ├── AccountingService.java
│   │   ├── AuthService.java
│   │   └── FinancialSummary.java
│   └── ui/
│       ├── LoginWindow.java
│       ├── MainWindow.java
│       └── Ui.java
└── test/
    └── AccountingServiceTest.java
```

## Run

From the project directory:

```powershell
mvn javafx:run
```

On macOS or Linux, run the same Maven command from a terminal. The app creates
the SQLite database automatically at:

```text
%USERPROFILE%\.accounting-system\accounting.db
```

On macOS/Linux the equivalent location is
`~/.accounting-system/accounting.db`. To use another database file, pass
`-Daccounting.db=C:\path\to\accounting.db` to Maven, for example:

```powershell
mvn -Daccounting.db="D:\Accounting\accounting.db" javafx:run
```

The database contains user accounts, chart of accounts, and accounting entries.
Passwords are stored as PBKDF2-HMAC-SHA256 hashes with a distinct random salt;
password text is never persisted. All database inputs use prepared statements,
and accounting queries are scoped to the logged-in user.

The old prototype's `users.txt` files are not read or imported. They may
contain credentials created by the previous plaintext-password version; review
and securely remove those legacy files after preserving anything you need.

## Build and tests

```powershell
mvn test
mvn package
```

## Windows app image and installer

On Windows, install a 64-bit JDK 25 and Maven 3.8 or newer, then open
PowerShell in the project folder. Create a portable app image that includes its
own Java runtime:

```powershell
.\package-windows.ps1 -Type app-image
```

If PowerShell's execution policy blocks the script, run it in a one-off
PowerShell process without changing the machine's policy:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\package-windows.ps1 -Type app-image
```

The app image is written to `target\dist\app-image\FinLedgerAccounting`.
Run `FinLedgerAccounting.exe` inside that folder; you can zip and share the
whole folder without requiring users to install Java.

To also create a Windows MSI installer, install WiX Toolset 3 and ensure
`candle.exe` and `light.exe` are on `PATH`, then run:

```powershell
.\package-windows.ps1 -Type both
```

The MSI is written to `target\dist\installer\FinLedgerAccounting-1.0.0.msi`.
It creates Start-menu and desktop shortcuts. Use `-Type msi` to build only the
installer. The build requires internet access the first time to download Maven
dependencies. User data remains in `%USERPROFILE%\.accounting-system`, outside
the installed application directory.

The application window and Windows executable both use the FinLedger icon.
Replace `src\main\resources\ui\finledger.png` and
`src\main\resources\ui\finledger.ico` with your own PNG and Windows `.ico`
files, then rebuild the app image or installer. Use a square, high-resolution
icon (256 × 256 pixels or larger) for best results.

## Manual test steps

1. Launch the application, create a user with a password of at least eight
   characters, log out, and verify that the same credentials can log in again.
2. Add a regular transaction dated today: description `Owner investment`,
   debit `101 - Cash`, credit `301 - Owner's Capital`, amount `50,000`.
3. Add `Purchased supplies`: debit `103 - Supplies`, credit `101 - Cash`,
   amount `2,500`. Confirm the Accounts tab shows the corresponding balances
   and that the balance sheet is balanced.
4. Search the Transactions tab by `supplies`, export the filtered transactions
   with **Save CSV**, edit an amount, and delete an entry after confirming the
   prompt. Confirm regular transactions appear in the journal and ledger but
   not in the Adjustments tab.
5. Add an adjusting entry using `Supplies Used`, debit `510 - Supplies
   Expense`, credit `103 - Supplies`, amount `500`. Confirm it appears in the
   General Journal, General Ledger, and Adjustments. In Adjustments, verify
   that the unified worksheet updates its adjusting, adjusted trial balance,
   income statement, owner's equity, and balance sheet columns; confirm the
   Balance Sheet tab shows the adjusted balances and net income.
6. Add a second user. Verify that their accounts and reports are independent
   from the first user's data.
7. Use **Save** to create a database backup, then **Load** to restore it after
   confirming the warning. Restore replaces the local database for every user.
8. Use **Print / Export PDF** on the worksheet or Balance Sheet. Choose an installed
   PDF printer (for example, Microsoft Print to PDF) to save a PDF.

Amounts are stored as integer cents to avoid floating-point rounding. Reports
are recomputed from journal entries; the Recompute Balances action refreshes
the displays from the database.
