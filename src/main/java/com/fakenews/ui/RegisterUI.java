package com.fakenews.ui;

import com.fakenews.dao.UserDAO;
import com.fakenews.model.User;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

public class RegisterUI extends JFrame {
    private JTextField usernameField;
    private JTextField emailField;
    private JTextField fullNameField;
    private JPasswordField passwordField;
    private JPasswordField confirmPasswordField;
    private JButton registerButton;
    private JButton backToLoginButton;
    private UserDAO userDAO;

    public RegisterUI() {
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
        setTitle("Fake News Detector - Register");
        setSize(450, 650);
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
                Color color1 = new Color(76, 175, 80);
                Color color2 = new Color(56, 142, 60);
                GradientPaint gp = new GradientPaint(0, 0, color1, 0, h, color2);
                g2d.setPaint(gp);
                g2d.fillRect(0, 0, w, h);
            }
        };
        mainPanel.setLayout(null);

        // Title
        JLabel titleLabel = new JLabel("Create Account");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 28));
        titleLabel.setForeground(Color.WHITE);
        titleLabel.setBounds(120, 30, 250, 40);
        mainPanel.add(titleLabel);

        JLabel subtitleLabel = new JLabel("Join the fight against misinformation");
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        subtitleLabel.setForeground(new Color(200, 255, 200));
        subtitleLabel.setBounds(95, 70, 300, 25);
        mainPanel.add(subtitleLabel);

        // Register Panel
        JPanel registerPanel = new JPanel();
        registerPanel.setBackground(Color.WHITE);
        registerPanel.setBounds(50, 120, 350, 430);
        registerPanel.setLayout(null);
        registerPanel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200), 1),
            BorderFactory.createEmptyBorder(20, 20, 20, 20)
        ));

        int yPos = 20;
        int fieldHeight = 35;
        int spacing = 70;

        // Full Name
        JLabel fullNameLabel = new JLabel("Full Name");
        fullNameLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        fullNameLabel.setBounds(30, yPos, 100, 25);
        registerPanel.add(fullNameLabel);

        fullNameField = new JTextField();
        fullNameField.setBounds(30, yPos + 30, 290, fieldHeight);
        fullNameField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        fullNameField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        registerPanel.add(fullNameField);

        yPos += spacing;

        // Email
        JLabel emailLabel = new JLabel("Email");
        emailLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        emailLabel.setBounds(30, yPos, 100, 25);
        registerPanel.add(emailLabel);

        emailField = new JTextField();
        emailField.setBounds(30, yPos + 30, 290, fieldHeight);
        emailField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        emailField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        registerPanel.add(emailField);

        yPos += spacing;

        // Username
        JLabel usernameLabel = new JLabel("Username");
        usernameLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        usernameLabel.setBounds(30, yPos, 100, 25);
        registerPanel.add(usernameLabel);

        usernameField = new JTextField();
        usernameField.setBounds(30, yPos + 30, 290, fieldHeight);
        usernameField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        usernameField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        registerPanel.add(usernameField);

        yPos += spacing;

        // Password
        JLabel passwordLabel = new JLabel("Password");
        passwordLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        passwordLabel.setBounds(30, yPos, 100, 25);
        registerPanel.add(passwordLabel);

        passwordField = new JPasswordField();
        passwordField.setBounds(30, yPos + 30, 290, fieldHeight);
        passwordField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        passwordField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        registerPanel.add(passwordField);

        yPos += spacing;

        // Confirm Password
        JLabel confirmPasswordLabel = new JLabel("Confirm Password");
        confirmPasswordLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        confirmPasswordLabel.setBounds(30, yPos, 150, 25);
        registerPanel.add(confirmPasswordLabel);

        confirmPasswordField = new JPasswordField();
        confirmPasswordField.setBounds(30, yPos + 30, 290, fieldHeight);
        confirmPasswordField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        confirmPasswordField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));
        registerPanel.add(confirmPasswordField);

        yPos += spacing + 10;

        // Register Button
        registerButton = new JButton("REGISTER");
        registerButton.setBounds(30, yPos, 290, 40);
        registerButton.setFont(new Font("Segoe UI", Font.BOLD, 14));
        registerButton.setForeground(Color.WHITE);
        registerButton.setBackground(new Color(76, 175, 80));
        registerButton.setBorderPainted(false);
        registerButton.setFocusPainted(false);
        registerButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        registerButton.addActionListener(e -> handleRegister());
        registerButton.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                registerButton.setBackground(new Color(56, 142, 60));
            }
            public void mouseExited(MouseEvent e) {
                registerButton.setBackground(new Color(76, 175, 80));
            }
        });
        registerPanel.add(registerButton);

        mainPanel.add(registerPanel);

        // Back to Login Button
        backToLoginButton = new JButton("← Back to Login");
        backToLoginButton.setBounds(140, 570, 170, 30);
        backToLoginButton.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        backToLoginButton.setForeground(Color.WHITE);
        backToLoginButton.setBackground(new Color(76, 175, 80));
        backToLoginButton.setBorderPainted(false);
        backToLoginButton.setFocusPainted(false);
        backToLoginButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        backToLoginButton.addActionListener(e -> backToLogin());
        mainPanel.add(backToLoginButton);

        add(mainPanel);
    }

    private void setDesign() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleRegister() {
        String fullName = fullNameField.getText().trim();
        String email = emailField.getText().trim();
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        String confirmPassword = new String(confirmPasswordField.getPassword());

        // Validation
        if (fullName.isEmpty() || email.isEmpty() || username.isEmpty() || 
            password.isEmpty() || confirmPassword.isEmpty()) {
            JOptionPane.showMessageDialog(this, 
                "All fields are required", 
                "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!email.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            JOptionPane.showMessageDialog(this, 
                "Please enter a valid email address", 
                "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (username.length() < 3) {
            JOptionPane.showMessageDialog(this, 
                "Username must be at least 3 characters long", 
                "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (password.length() < 6) {
            JOptionPane.showMessageDialog(this, 
                "Password must be at least 6 characters long", 
                "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!password.equals(confirmPassword)) {
            JOptionPane.showMessageDialog(this, 
                "Passwords do not match", 
                "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            User user = new User();
            user.setUsername(username);
            user.setEmail(email);
            user.setPassword(password);
            user.setFullName(fullName);

            boolean success = userDAO.registerUser(user);
            
            if (success) {
                JOptionPane.showMessageDialog(this, 
                    "Registration successful! You can now login.", 
                    "Success", JOptionPane.INFORMATION_MESSAGE);
                backToLogin();
            } else {
                JOptionPane.showMessageDialog(this, 
                    "Registration failed. Username or email might already exist.", 
                    "Registration Failed", JOptionPane.ERROR_MESSAGE);
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, 
                "Registration error: " + e.getMessage(), 
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void backToLogin() {
        SwingUtilities.invokeLater(() -> {
            new LoginUI().setVisible(true);
            dispose();
        });
    }
}
