package com.library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.sql.*;
import java.time.LocalDate;

public class LibraryApp extends JFrame {

    private static final String DB_URL = "jdbc:sqlite:library.db";

    private JTable bookTable;
    private JTable issueTable;

    private DefaultTableModel bookModel;
    private DefaultTableModel issueModel;

    public LibraryApp() {

        setTitle("Book Issue and Return Management System");
        setSize(1000, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        initializeDatabase();
        createGUI();
        loadBooks();
        loadIssues();
    }

    // DATABASE CONNECTION
    private Connection connect() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    // CREATE DATABASE TABLES
    private void initializeDatabase() {

        try (Connection con = connect();
             Statement st = con.createStatement()) {

            st.execute("""
                CREATE TABLE IF NOT EXISTS books (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    author TEXT NOT NULL,
                    total_copies INTEGER NOT NULL,
                    available_copies INTEGER NOT NULL
                )
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS issues (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    book_id INTEGER NOT NULL,
                    student_name TEXT NOT NULL,
                    issue_date TEXT NOT NULL,
                    return_date TEXT,
                    status TEXT NOT NULL,
                    FOREIGN KEY(book_id) REFERENCES books(id)
                )
            """);

        } catch (SQLException e) {
            showError(e.getMessage());
        }
    }

    // CREATE GUI
    private void createGUI() {

        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));

        JLabel heading = new JLabel(
            "BOOK ISSUE AND RETURN MANAGEMENT SYSTEM",
            JLabel.CENTER
        );

        heading.setFont(new Font("Arial", Font.BOLD, 23));
        heading.setForeground(new Color(25, 70, 120));

        mainPanel.add(heading, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();

        // BOOK TABLE
        bookModel = new DefaultTableModel(
            new String[]{"ID", "Book Title", "Author",
                         "Total Copies", "Available Copies"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        bookTable = new JTable(bookModel);
        bookTable.setRowHeight(25);

        // ISSUE TABLE
        issueModel = new DefaultTableModel(
            new String[]{"Issue ID", "Book ID", "Book Title",
                         "Student Name", "Issue Date",
                         "Return Date", "Status"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        issueTable = new JTable(issueModel);
        issueTable.setRowHeight(25);

        tabs.addTab("Book Availability",
            new JScrollPane(bookTable));

        tabs.addTab("Issue / Return Records",
            new JScrollPane(issueTable));

        mainPanel.add(tabs, BorderLayout.CENTER);

        // BUTTON PANEL
        JPanel buttonPanel = new JPanel(
            new FlowLayout(FlowLayout.CENTER, 15, 10)
        );

        JButton addButton = new JButton("Add Book");
        JButton issueButton = new JButton("Issue Book");
        JButton returnButton = new JButton("Return Book");
        JButton refreshButton = new JButton("Refresh");

        addButton.addActionListener(e -> addBook());
        issueButton.addActionListener(e -> issueBook());
        returnButton.addActionListener(e -> returnBook());
        refreshButton.addActionListener(e -> refreshTables());

        buttonPanel.add(addButton);
        buttonPanel.add(issueButton);
        buttonPanel.add(returnButton);
        buttonPanel.add(refreshButton);

        mainPanel.add(buttonPanel, BorderLayout.SOUTH);

        add(mainPanel);
    }

    // ADD NEW BOOK
    private void addBook() {

        JTextField titleField = new JTextField();
        JTextField authorField = new JTextField();
        JTextField copiesField = new JTextField();

        Object[] fields = {
            "Book Title:", titleField,
            "Author Name:", authorField,
            "Number of Copies:", copiesField
        };

        int result = JOptionPane.showConfirmDialog(
            this, fields, "Add New Book",
            JOptionPane.OK_CANCEL_OPTION
        );

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        String title = titleField.getText().trim();
        String author = authorField.getText().trim();

        if (title.isEmpty() || author.isEmpty()) {
            showError("Please enter book title and author.");
            return;
        }

        try {
            int copies = Integer.parseInt(copiesField.getText().trim());

            if (copies <= 0) {
                showError("Number of copies must be greater than zero.");
                return;
            }

            try (Connection con = connect();
                 PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO books " +
                    "(title, author, total_copies, available_copies) " +
                    "VALUES (?, ?, ?, ?)")) {

                ps.setString(1, title);
                ps.setString(2, author);
                ps.setInt(3, copies);
                ps.setInt(4, copies);

                ps.executeUpdate();
            }

            JOptionPane.showMessageDialog(
                this, "Book added successfully!"
            );

            refreshTables();

        } catch (NumberFormatException e) {
            showError("Enter a valid number of copies.");
        } catch (SQLException e) {
            showError(e.getMessage());
        }
    }

    // ISSUE BOOK
    private void issueBook() {

        int row = bookTable.getSelectedRow();

        if (row == -1) {
            showError("Please select a book from Book Availability.");
            return;
        }

        int bookId = (int) bookModel.getValueAt(row, 0);

        String title = bookModel.getValueAt(row, 1).toString();

        int available = (int) bookModel.getValueAt(row, 4);

        if (available <= 0) {
            showError("This book is currently unavailable.");
            return;
        }

        String student = JOptionPane.showInputDialog(
            this, "Enter Student Name:"
        );

        if (student == null) {
            return;
        }

        student = student.trim();

        if (student.isEmpty()) {
            showError("Student name cannot be empty.");
            return;
        }

        String sql = "UPDATE books SET available_copies = " +
                     "available_copies - 1 " +
                     "WHERE id = ? AND available_copies > 0";

        try (Connection con = connect()) {

            con.setAutoCommit(false);

            try {
                int updated;

                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setInt(1, bookId);
                    updated = ps.executeUpdate();
                }

                if (updated == 0) {
                    throw new SQLException("Book is no longer available.");
                }

                try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO issues " +
                    "(book_id, student_name, issue_date, status) " +
                    "VALUES (?, ?, ?, 'ISSUED')")) {

                    ps.setInt(1, bookId);
                    ps.setString(2, student);
                    ps.setString(3, LocalDate.now().toString());

                    ps.executeUpdate();
                }

                con.commit();

                JOptionPane.showMessageDialog(
                    this,
                    "Book issued successfully!\nBook: " + title +
                    "\nStudent: " + student
                );

            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }

            refreshTables();

        } catch (SQLException e) {
            showError(e.getMessage());
        }
    }

    // RETURN BOOK
    private void returnBook() {

        int row = issueTable.getSelectedRow();

        if (row == -1) {
            showError("Please select an issued book from Issue / Return Records.");
            return;
        }

        int issueId = (int) issueModel.getValueAt(row, 0);

        String status = issueModel.getValueAt(row, 6).toString();

        if (!status.equals("ISSUED")) {
            showError("This book has already been returned.");
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
            this,
            "Are you sure you want to return this book?",
            "Confirm Return",
            JOptionPane.YES_NO_OPTION
        );

        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        try (Connection con = connect()) {

            con.setAutoCommit(false);

            try {
                int bookId;

                // Get book ID only for an active issue
                try (PreparedStatement ps = con.prepareStatement(
                    "SELECT book_id FROM issues " +
                    "WHERE id = ? AND status = 'ISSUED'")) {

                    ps.setInt(1, issueId);

                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new SQLException(
                                "Issue record is already returned."
                            );
                        }

                        bookId = rs.getInt("book_id");
                    }
                }

                // Update issue record
                try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE issues SET status = 'RETURNED', " +
                    "return_date = ? WHERE id = ? AND status = 'ISSUED'")) {

                    ps.setString(1, LocalDate.now().toString());
                    ps.setInt(2, issueId);

                    if (ps.executeUpdate() != 1) {
                        throw new SQLException("Return operation failed.");
                    }
                }

                // Increase available copies
                try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE books SET available_copies = " +
                    "available_copies + 1 WHERE id = ?")) {

                    ps.setInt(1, bookId);

                    if (ps.executeUpdate() != 1) {
                        throw new SQLException("Book record not found.");
                    }
                }

                con.commit();

                JOptionPane.showMessageDialog(
                    this, "Book returned successfully!"
                );

            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }

            refreshTables();

        } catch (SQLException e) {
            showError(e.getMessage());
        }
    }

    // LOAD ALL BOOKS
    private void loadBooks() {

        bookModel.setRowCount(0);

        String sql = "SELECT * FROM books ORDER BY id";

        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {

                bookModel.addRow(new Object[]{
                    rs.getInt("id"),
                    rs.getString("title"),
                    rs.getString("author"),
                    rs.getInt("total_copies"),
                    rs.getInt("available_copies")
                });
            }

        } catch (SQLException e) {
            showError(e.getMessage());
        }
    }

    // LOAD ISSUE AND RETURN RECORDS
    private void loadIssues() {

        issueModel.setRowCount(0);

        String sql =
            "SELECT i.id, i.book_id, b.title, i.student_name, " +
            "i.issue_date, i.return_date, i.status " +
            "FROM issues i " +
            "JOIN books b ON i.book_id = b.id " +
            "ORDER BY i.id DESC";

        try (Connection con = connect();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {

                issueModel.addRow(new Object[]{
                    rs.getInt("id"),
                    rs.getInt("book_id"),
                    rs.getString("title"),
                    rs.getString("student_name"),
                    rs.getString("issue_date"),
                    rs.getString("return_date") == null
                        ? "-" : rs.getString("return_date"),
                    rs.getString("status")
                });
            }

        } catch (SQLException e) {
            showError(e.getMessage());
        }
    }

    // REFRESH BOTH TABLES
    private void refreshTables() {
        loadBooks();
        loadIssues();
    }

    // ERROR MESSAGE
    private void showError(String message) {
        JOptionPane.showMessageDialog(
            this,
            message,
            "Error",
            JOptionPane.ERROR_MESSAGE
        );
    }

    // MAIN METHOD
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(
                    UIManager.getSystemLookAndFeelClassName()
                );
            } catch (Exception e) {
                // Use default Swing appearance
            }

            new LibraryApp().setVisible(true);
        });
    }
}
