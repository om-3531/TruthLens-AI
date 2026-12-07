package com.fakenews.ui;

import com.fakenews.dao.UserDAO;
import com.fakenews.model.User;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

public class LoginUI extends JFrame {
    private JTextField usernameField;
    private JPasswordField passwordField;
    private JButton loginButton;
    private JButton registerButton;
    private UserDAO userDAO;

    public LoginUI() {
        try {
            userDAO = new UserDAO();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, 
                "Database connection failed: " + e.getMessage(), 
                "Error", JOptionPane.ERROR_MESSAGE);
        }

        initComponents();
        setDesign();
    }

    private void initComponents() {
        setTitle("Fake News Detector - Login");
        setSize(450, 620);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setResizable(false);

        // Main Panel with gradient background
        JPanel mainPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                int w = getWidth(), h = getHeight();
                Color color1 = new Color(33, 150, 243);
                Color color2 = new Color(21, 101, 192);
                GradientPaint gp = new GradientPaint(0, 0, color1, 0, h, color2);
                g2d.setPaint(gp);
                g2d.fillRect(0, 0, w, h);
            }
        };
        mainPanel.setLayout(null);

        // Logo Panel - Circular Badge
        JPanel logoBadge = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                
                // Draw circular background
                g2d.setColor(Color.WHITE);
                g2d.fillOval(10, 10, 70, 70);
                
                // Draw border
                g2d.setColor(new Color(21, 101, 192));
                g2d.setStroke(new BasicStroke(3));
                g2d.drawOval(10, 10, 70, 70);
                
                // Draw checkmark icon
                g2d.setColor(new Color(21, 101, 192));
                g2d.setFont(new Font("Segoe UI", Font.BOLD, 45));
                g2d.drawString("✓", 35, 70);
            }
        };
        logoBadge.setOpaque(false);
        logoBadge.setBounds(175, 15, 100, 90);
        mainPanel.add(logoBadge);

        // Logo/Title
        JLabel titleLabel = new JLabel("Fake News Detector");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 28));
        titleLabel.setForeground(Color.WHITE);
        titleLabel.setBounds(50, 105, 350, 40);
        mainPanel.add(titleLabel);

        JLabel subtitleLabel = new JLabel("AI-Powered Truth Verification");
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        subtitleLabel.setForeground(new Color(200, 230, 255));
        subtitleLabel.setBounds(115, 145, 250, 25);
        mainPanel.add(subtitleLabel);

        // Login Panel
        JPanel loginPanel = new JPanel();
        loginPanel.setBackground(Color.WHITE);
        loginPanel.setBounds(50, 200, 350, 300);
        loginPanel.setLayout(null);
        loginPanel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
            BorderFactory.createEmptyBorder(20, 20, 20, 20)
        ));

        // Username
        JLabel usernameLabel = new JLabel("Username");
        usernameLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        usernameLabel.setBounds(30, 30, 100, 25);
        loginPanel.add(usernameLabel);

        usernameField = new JTextField();
        usernameField.setBounds(30, 60, 290, 35);
        usernameField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        usernameField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        loginPanel.add(usernameField);

        // Password
        JLabel passwordLabel = new JLabel("Password");
        passwordLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        passwordLabel.setBounds(30, 110, 100, 25);
        loginPanel.add(passwordLabel);

        passwordField = new JPasswordField();
        passwordField.setBounds(30, 140, 290, 35);
        passwordField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        passwordField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        loginPanel.add(passwordField);

        // Login Button
        loginButton = new JButton("LOGIN");
        loginButton.setBounds(30, 195, 290, 40);
        loginButton.setFont(new Font("Segoe UI", Font.BOLD, 14));
        loginButton.setForeground(Color.WHITE);
        loginButton.setBackground(new Color(33, 150, 243));
        loginButton.setBorderPainted(false);
        loginButton.setFocusPainted(false);
        loginButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        loginButton.addActionListener(e -> handleLogin());
        loginButton.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                loginButton.setBackground(new Color(25, 118, 210));
            }
            public void mouseExited(MouseEvent e) {
                loginButton.setBackground(new Color(33, 150, 243));
            }
        });
        loginPanel.add(loginButton);

        // Register Button
        registerButton = new JButton("Create New Account");
        registerButton.setBounds(30, 245, 290, 35);
        registerButton.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        registerButton.setForeground(new Color(33, 150, 243));
        registerButton.setBackground(Color.WHITE);
        registerButton.setBorder(BorderFactory.createLineBorder(new Color(33, 150, 243)));
        registerButton.setFocusPainted(false);
        registerButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        registerButton.addActionListener(e -> openRegisterUI());
        registerButton.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                registerButton.setBackground(new Color(240, 248, 255));
            }
            public void mouseExited(MouseEvent e) {
                registerButton.setBackground(Color.WHITE);
            }
        });
        loginPanel.add(registerButton);

        mainPanel.add(loginPanel);

        // Footer
        JLabel footerLabel = new JLabel("Powered by Google Gemini AI");
        footerLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        footerLabel.setForeground(new Color(200, 230, 255));
        footerLabel.setBounds(140, 540, 200, 20);
        mainPanel.add(footerLabel);

        add(mainPanel);

        // Enter key support
        passwordField.addActionListener(e -> handleLogin());
    }

    private void setDesign() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (username.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, 
                "Please enter both username and password", 
                "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            User user = userDAO.loginUser(username, password);
            if (user != null) {
                JOptionPane.showMessageDialog(this, 
                    "Welcome back, " + user.getFullName() + "!", 
                    "Login Successful", JOptionPane.INFORMATION_MESSAGE);
                
                // Open Main Dashboard
                SwingUtilities.invokeLater(() -> {
                    new DashboardUI(user).setVisible(true);
                    dispose();
                });
            } else {
                JOptionPane.showMessageDialog(this, 
                    "Invalid username or password", 
                    "Login Failed", JOptionPane.ERROR_MESSAGE);
                passwordField.setText("");
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, 
                "Login error: " + e.getMessage(), 
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openRegisterUI() {
        SwingUtilities.invokeLater(() -> {
            new RegisterUI().setVisible(true);
            dispose();
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            new LoginUI().setVisible(true);
        });
    }
}
