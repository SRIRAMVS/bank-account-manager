# Bank Account Management System

**[Sriram Elumalai](https://github.com/SRIRAMVS)** · Java 21 · JDBC · MySQL · H2

A console simulation for exploring how a database keeps balances and transaction histories consistent. Open accounts, deposit and withdraw money, transfer between accounts and inspect the ledger. Use fictional data only.

[Simulate a transfer in your browser](https://sriramvs.github.io/SRIRAMVS/#bank) · [View the Java implementation](Bank.java)

## Try the demo

Download [H2 2.3.232](https://repo.maven.apache.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar) into the project folder. With JDK 21, run the following command. The in-memory demo resets when you exit.

```sh
java -cp h2-2.3.232.jar Bank.java
```

Paste these commands into the console.

```text
open 1 Anu
open 2 Raj
deposit 1 1000
transfer 1 2 250.50
withdraw 2 50
transfer 1 99 100
balance 1
balance 2
history 1
exit
```

The last transfer fails because account 99 does not exist. Anu still has **₹749.50** and Raj has **₹200.50**.

![Example H2 session showing a rejected transfer, final balances and Anu’s ledger.](example.png)

## Design

- Each account has a primary key. The ledger references that key and records signed changes, timestamps and the other account when applicable.
- A conditional SQL update checks that each debit leaves a nonnegative balance. Java BigDecimal and SQL DECIMAL preserve paise.
- Both sides of a transfer and their ledger entries share a single database transaction. If the credit fails, the debit rolls back.

## Testing

Run `java -cp h2-2.3.232.jar Bank.java test` to check the balances, ledger counts, overdraft rejection and rollback in H2's MySQL mode.

## Persistent MySQL option

Create an empty MySQL database with InnoDB as the default engine. Set BANK_URL to `jdbc:mysql://localhost:3306/bank_demo` and provide BANK_USER and BANK_PASSWORD as environment variables. The database user needs permission to create tables, select, insert and update. Download MySQL Connector/J and save its driver JAR as mysql.jar. Run `java -cp mysql.jar Bank.java`.

The demo was tested with H2. A live MySQL server has not been tested. This educational simulation has no login or access controls.
