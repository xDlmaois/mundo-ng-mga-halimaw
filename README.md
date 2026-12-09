<div align="center">

# ACCOUNTWINKS

**Double-entry bookkeeping on your desktop, from journal entry to balance sheet.**

![Java](https://img.shields.io/badge/Java-25%2B-ED8B00?logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/UI-JavaFX-1F6FEB)
![SQLite](https://img.shields.io/badge/Database-SQLite-003B57?logo=sqlite&logoColor=white)
![Maven](https://img.shields.io/badge/Build-Maven-C71A36?logo=apachemaven&logoColor=white)

[Features](#-features) • [Quick start](#-quick-start) • [Data and security](#-data-and-security) • [Packaging](#-windows-packaging) • [Testing](#-testing)

</div>

---

## ✨ Features

| | |
|---|---|
| 👤 **Per-user books** | Each user has independent accounts and reports |
| 🔁 **Double-entry** | Regular transactions and adjusting entries |
| 📒 **Journal and ledger** | General journal and general ledger views |
| 🧮 **Unified worksheet** | Adjustments through to the financial statement columns |
| ⚖️ **Balance sheet** | Adjusted balances and net income |
| 📤 **Export** | CSV for transactions, print or PDF for reports |
| 💾 **Backup and restore** | Save and load the whole database |

## 🚀 Quick start

**You need:**

- JDK 25 or newer
- Maven 3.8 or newer
- Internet access for the first build, to download dependencies

JavaFX and SQLite come in through Maven, so there is no database server or separate JavaFX install.

**Run it** from the project directory (Windows, macOS, or Linux):

```bash
mvn javafx:run
```

**Build and test:**

```bash
mvn test
mvn package
```

## 🔐 Data and security

The SQLite database is created automatically. It holds user accounts, the chart of accounts, and accounting entries.

| Platform | Location |
|---|---|
| Windows | `%USERPROFILE%\.accounting-system\accounting.db` |
| macOS / Linux | `~/.accounting-system/accounting.db` |

To use a different database file:

```powershell
mvn -Daccounting.db="D:\Accounting\accounting.db" javafx:run
```

- Passwords are stored as PBKDF2-HMAC-SHA256 hashes with a distinct random salt. Password text is never persisted.
- All database inputs use prepared statements.
- Accounting queries are scoped to the logged-in user.
- Amounts are stored as integer cents to avoid floating-point rounding.
- Reports are recomputed from journal entries. **Recompute Balances** refreshes the displays from the database.

> [!WARNING]
> The old prototype's `users.txt` files are not read or imported. They may contain **plaintext passwords**. Preserve anything you need, then securely remove them.

## 📦 Windows packaging

Requires a 64-bit JDK 25 and Maven 3.8 or newer. Run these in PowerShell from the project folder.

### Portable app image

Includes its own Java runtime:

```powershell
.\package-windows.ps1 -Type app-image
```

Output: `target\dist\app-image\FinLedgerAccounting`. Run `FinLedgerAccounting.exe` inside it. You can zip and share the whole folder, and users don't need Java installed.

<details>
<summary><b>PowerShell blocks the script?</b></summary>

<br>

Run it in a one-off process without changing the machine's policy:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\package-windows.ps1 -Type app-image
```

</details>

### MSI installer

Install WiX Toolset 3, make sure `candle.exe` and `light.exe` are on `PATH`, then run:

```powershell
.\package-windows.ps1 -Type both
```

Use `-Type msi` to build only the installer.

Output: `target\dist\installer\FinLedgerAccounting-1.0.0.msi`. It creates Start menu and desktop shortcuts. User data stays in `%USERPROFILE%\.accounting-system`, outside the install directory.

<details>
<summary><b>Changing the app icon</b></summary>

<br>

Replace these files, then rebuild the app image or installer:

- `src\main\resources\ui\finledger.png`
- `src\main\resources\ui\finledger.ico`

Use a square icon, 256 × 256 pixels or larger.

</details>

## 🗂 Project structure

```text
Acctg21/
├── pom.xml
├── README.md
├── package-windows.ps1
├── src/
│   ├── Main.java
│   ├── data/        # Database, Account/Transaction/User repositories
│   ├── model/       # Account, Entry, User
│   ├── service/     # AccountingService, AuthService, FinancialSummary
│   └── ui/          # LoginWindow, MainWindow, Ui
└── test/
    └── AccountingServiceTest.java
```

## 🧪 Testing

Automated tests run with `mvn test`.

<details>
<summary><b>Manual test walkthrough</b></summary>

<br>

1. **Sign up.** Create a user with a password of at least eight characters, log out, and log in again.
2. **Add a transaction** dated today:

   | Description | Debit | Credit | Amount |
   |---|---|---|---:|
   | `Owner investment` | `101 - Cash` | `301 - Owner's Capital` | 50,000 |

3. **Add a second transaction:**

   | Description | Debit | Credit | Amount |
   |---|---|---|---:|
   | `Purchased supplies` | `103 - Supplies` | `101 - Cash` | 2,500 |

   Confirm the Accounts tab shows the balances and the balance sheet is balanced.
4. **Search, export, edit, delete.** In Transactions, search for `supplies`, export the results with **Save CSV**, edit an amount, and delete an entry after confirming the prompt. Regular transactions should appear in the journal and ledger, but not in Adjustments.
5. **Add an adjusting entry:**

   | Description | Debit | Credit | Amount |
   |---|---|---|---:|
   | `Supplies Used` | `510 - Supplies Expense` | `103 - Supplies` | 500 |

   Confirm it appears in the General Journal, General Ledger, and Adjustments. The worksheet should update its adjusting, adjusted trial balance, income statement, owner's equity, and balance sheet columns. The Balance Sheet tab should show adjusted balances and net income.
6. **Check isolation.** Add a second user and verify their accounts and reports are independent.
7. **Back up and restore.** Use **Save**, then **Load** and confirm the warning. Restore replaces the local database for **every user**.
8. **Print.** Use **Print / Export PDF** on the worksheet or Balance Sheet and choose a PDF printer, such as Microsoft Print to PDF.

</details>
