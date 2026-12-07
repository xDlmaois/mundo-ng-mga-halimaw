# Code Overview

The project separates JavaFX presentation (`ui`), application rules (`service`),
domain records (`model`), and SQLite persistence (`data`). `Main` creates one
database/service pair and routes the user between the login and accounting
views.

## Application and authentication

- `Main.java` starts JavaFX and opens the login/signup view.
- `ui/LoginWindow.java` renders login and signup forms and displays validation
  and authentication errors inline.
- `service/AuthService.java` validates registration input and seeds the
  default chart of accounts after signup.
- `data/UserRepository.java` persists user accounts and verifies passwords.
  Passwords are hashed with PBKDF2-HMAC-SHA256 using a random, per-user salt.
- `model/User.java` is the authenticated user's ID and display identity; it
  does not contain password material.

## Accounting data and calculations

- `model/Account.java` describes account number, type, and contra-account
  normal-balance behavior.
- `model/Entry.java` represents one balanced debit-and-credit entry, stored in
  integer cents.
- `data/AccountRepository.java` seeds and reads each user's chart of accounts.
- `data/TransactionRepository.java` reads and writes regular and adjusting
  entries. Data changes and reads are restricted by `user_id`; selected
  account IDs are checked against the same user.
- `service/AccountingService.java` validates entries and computes account
  balances, running ledgers, and financial summaries from journal postings.
- `service/FinancialSummary.java` carries calculated statement totals.

## Desktop screens

- `ui/MainWindow.java` contains the seven accounting tabs, backup/restore
  controls, entry CRUD, a unified worksheet in Adjustments, and the Balance
  Sheet view. Displayed totals are refreshed from persisted entries.
- `ui/Ui.java` provides shared JavaFX styling, table, amount parsing, and
  currency formatting helpers.

## Database and build

- `data/Database.java` creates the SQLite file and schema on first run, enables
  foreign keys on every connection, and safely validates database backups
  before restoring them.
- `pom.xml` targets Java 25 and resolves JavaFX, SQLite JDBC, and test
  dependencies.
- `test/AccountingServiceTest.java` verifies salted password storage,
  per-user ledger isolation, adjustment calculations, and backup restoration.

See [README.md](./README.md) for project structure, run/build commands, and
manual test instructions.
