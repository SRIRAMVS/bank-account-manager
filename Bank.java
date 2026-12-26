import java.math.BigDecimal;
import java.sql.*;
import java.util.Scanner;

public class Bank {
    final Connection db;

    Bank(Connection connection) throws SQLException {
        db = connection;
        try (Statement s = db.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS accounts (id INT PRIMARY KEY, holder VARCHAR(80) NOT NULL, balance DECIMAL(15,2) NOT NULL DEFAULT 0 CHECK(balance >= 0))");
            s.execute("CREATE TABLE IF NOT EXISTS ledger (entry_id BIGINT AUTO_INCREMENT PRIMARY KEY, account_id INT NOT NULL, change_inr DECIMAL(15,2) NOT NULL, counterparty INT, posted TIMESTAMP DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(account_id) REFERENCES accounts(id))");
        }
    }

    void open(int id, String name) throws SQLException {
        if (id <= 0 || name.isBlank()) throw new IllegalArgumentException("Invalid account");
        try (var p = db.prepareStatement("INSERT INTO accounts(id,holder) VALUES (?,?)")) {
            p.setInt(1,id);
            p.setString(2,name);
            p.executeUpdate();
        }
    }

    BigDecimal balance(int id) throws SQLException {
        try (var p = db.prepareStatement("SELECT balance FROM accounts WHERE id=?")) {
            p.setInt(1,id);
            try (var r = p.executeQuery()) {
                if (!r.next()) throw new SQLException("Unknown account");
                return r.getBigDecimal(1);
            }
        }
    }

    private void post(int id, BigDecimal delta, Integer other) throws SQLException {
        try (var p = db.prepareStatement("UPDATE accounts SET balance=balance+? WHERE id=? AND balance+? >= 0")) {
            p.setBigDecimal(1, delta);
            p.setInt(2,id);
            p.setBigDecimal(3,delta);
            if (p.executeUpdate()!=1) throw new SQLException("Unknown account or insufficient funds");
        }
        try (var p = db.prepareStatement("INSERT INTO ledger(account_id,change_inr,counterparty) VALUES(?,?,?)")) {
            p.setInt(1,id);
            p.setBigDecimal(2,delta);
            p.setObject(3,other);
            p.executeUpdate();
        }
    }

    // A missing source means a cash deposit. A missing destination means a withdrawal.
    void move(Integer from, Integer to, String amount) throws SQLException {
        BigDecimal value = new BigDecimal(amount).setScale(2);
        if (value.signum() <= 0 || value.precision()>15 || java.util.Objects.equals(from,to))
            throw new IllegalArgumentException("Check amount and accounts");
        db.setAutoCommit(false);
        try {
            if (from != null) post(from,value.negate(),to);
            if (to != null) post(to,value,from);
            db.commit();
        } catch (SQLException e) {
            db.rollback();
            throw e;
        } finally {
            db.setAutoCommit(true);
        }
    }

    int history(int id) throws SQLException {
        int count = 0;
        try (var p = db.prepareStatement("SELECT posted,change_inr,counterparty FROM ledger WHERE account_id=? ORDER BY entry_id")) {
            p.setInt(1,id);
            try (var r = p.executeQuery()) {
                while (r.next()) {
                    System.out.printf("%s  INR %s  Other account: %s%n",r.getTimestamp(1),r.getBigDecimal(2),r.getObject(3));
                    count++;
                }
            }
        }
        return count;
    }

    void test() throws SQLException {
        open(1,"Anu");
        open(2,"Raj");
        move(null,1,"1000");
        move(1,2,"250.50");
        move(2,null,"50");
        for (int target : new int[]{2,99}) {
            try {
                move(1,target,target==2 ? "800" : "100");
                throw new AssertionError("Expected rejection");
            } catch (SQLException expected) {
                System.out.println(expected.getMessage());
            }
        }
        if (!balance(1).toPlainString().equals("749.50") ||
            !balance(2).toPlainString().equals("200.50") || history(1)!=2 || history(2)!=2)
            throw new AssertionError("Unexpected balances or history");
        System.out.println("Passed: balances, history, overdraft prevention and rollback");
    }

    public static void main(String[] args) throws Exception {
        boolean test = args.length>0 && args[0].equals("test");
        String url = System.getenv("BANK_URL");
        try (Connection db = test || url==null
                ? DriverManager.getConnection("jdbc:h2:mem:bank;MODE=MySQL")
                : DriverManager.getConnection(url,System.getenv("BANK_USER"),System.getenv("BANK_PASSWORD"))) {
            Bank bank = new Bank(db);
            if (test) { bank.test(); return; }
            System.out.println("open ID NAME | deposit ID AMOUNT | withdraw ID AMOUNT | transfer FROM TO AMOUNT | balance ID | history ID | exit");
            Scanner input = new Scanner(System.in);
            while (input.hasNextLine()) {
                String line = input.nextLine().trim();
                if (line.equals("exit")) break;
                try (Scanner command = new Scanner(line)) {
                    String action = command.next();
                    int id = command.nextInt();
                    switch (action) {
                        case "open" -> bank.open(id,command.nextLine().trim());
                        case "deposit" -> bank.move(null,id,command.next());
                        case "withdraw" -> bank.move(id,null,command.next());
                        case "transfer" -> bank.move(id,command.nextInt(),command.next());
                        case "history" -> bank.history(id);
                        case "balance" -> System.out.println("INR "+bank.balance(id));
                        default -> throw new IllegalArgumentException("Unknown command");
                    }
                } catch (SQLException | RuntimeException e) {
                    System.out.println("Rejected: "+e.getMessage());
                }
            }
        }
    }
}
