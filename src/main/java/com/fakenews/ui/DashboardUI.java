package com.fakenews.ui;

import com.fakenews.model.User;
import com.fakenews.service.GeminiAPIService;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;

public class DashboardUI extends JFrame {
    private User currentUser;
    private JTextArea newsTextArea;
    private JLabel resultLabel;
    private JTextArea analysisTextArea;
    private JButton analyzeButton;
    private JLabel statusLabel;
    private JProgressBar progressBar;

    public DashboardUI(User user) {
        this.currentUser = user;

        initComponents();
        setDesign();
    }

    private void initComponents() {
        setTitle("Fake News Detector - Dashboard");
        setSize(900, 700);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        // Header Panel
        JPanel headerPanel = createHeaderPanel();
        add(headerPanel, BorderLayout.NORTH);

        // Main Content Panel
        JPanel mainPanel = createMainPanel();
        add(mainPanel, BorderLayout.CENTER);

        // Footer Panel
        JPanel footerPanel = createFooterPanel();
        add(footerPanel, BorderLayout.SOUTH);
    }

    private JPanel createHeaderPanel() {
        JPanel headerPanel = new JPanel();
        headerPanel.setBackground(new Color(33, 150, 243));
        headerPanel.setPreferredSize(new Dimension(900, 80));
        headerPanel.setLayout(new BorderLayout(10, 0));
        headerPanel.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));

        // Title Section
        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 5));
        titlePanel.setOpaque(false);
        
        JLabel iconLabel = new JLabel("🛡️");
        iconLabel.setFont(new Font("Segoe UI", Font.PLAIN, 32));
        titlePanel.add(iconLabel);

        JPanel textPanel = new JPanel(new GridLayout(2, 1, 0, 0));
        textPanel.setOpaque(false);
        
        JLabel titleLabel = new JLabel("Fake News Detector");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 24));
        titleLabel.setForeground(Color.WHITE);
        textPanel.add(titleLabel);

        JLabel subtitleLabel = new JLabel("AI-Powered Truth Verification System");
        subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        subtitleLabel.setForeground(new Color(200, 230, 255));
        textPanel.add(subtitleLabel);
        
        titlePanel.add(textPanel);
        headerPanel.add(titlePanel, BorderLayout.WEST);

        // User Section
        JPanel userPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        userPanel.setOpaque(false);

        JLabel welcomeLabel = new JLabel("Welcome, " + currentUser.getFullName() + "  👤");
        welcomeLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
        welcomeLabel.setForeground(Color.WHITE);
        userPanel.add(welcomeLabel);

        JButton logoutButton = new JButton("Logout");
        logoutButton.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        logoutButton.setBackground(new Color(244, 67, 54));
        logoutButton.setForeground(Color.WHITE);
        logoutButton.setBorderPainted(false);
        logoutButton.setFocusPainted(false);
        logoutButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        logoutButton.addActionListener(e -> logout());
        userPanel.add(logoutButton);

        headerPanel.add(userPanel, BorderLayout.EAST);

        return headerPanel;
    }

    private JPanel createMainPanel() {
        JPanel mainPanel = new JPanel(new GridLayout(1, 2, 15, 0));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));
        mainPanel.setBackground(new Color(245, 245, 245));

        // Left Panel - Input
        JPanel leftPanel = createInputPanel();
        mainPanel.add(leftPanel);

        // Right Panel - Results
        JPanel rightPanel = createResultsPanel();
        mainPanel.add(rightPanel);

        return mainPanel;
    }

    private JPanel createInputPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BorderLayout(0, 10));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(220, 220, 220), 1),
            BorderFactory.createEmptyBorder(20, 20, 20, 20)
        ));

        // Title
        JLabel titleLabel = new JLabel("📝 Enter News Article");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        titleLabel.setForeground(new Color(33, 150, 243));
        panel.add(titleLabel, BorderLayout.NORTH);

        // Text Area
        newsTextArea = new JTextArea();
        newsTextArea.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        newsTextArea.setLineWrap(true);
        newsTextArea.setWrapStyleWord(true);
        newsTextArea.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        
        JScrollPane scrollPane = new JScrollPane(newsTextArea);
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(200, 200, 200)));
        panel.add(scrollPane, BorderLayout.CENTER);

        // Button Panel
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        buttonPanel.setOpaque(false);

        analyzeButton = new JButton("🔍 Analyze News");
        analyzeButton.setFont(new Font("Segoe UI", Font.BOLD, 15));
        analyzeButton.setPreferredSize(new Dimension(200, 45));
        analyzeButton.setBackground(new Color(76, 175, 80));
        analyzeButton.setForeground(Color.WHITE);
        analyzeButton.setBorderPainted(false);
        analyzeButton.setFocusPainted(false);
        analyzeButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        analyzeButton.addActionListener(e -> analyzeNews());
        analyzeButton.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                analyzeButton.setBackground(new Color(56, 142, 60));
            }
            public void mouseExited(MouseEvent e) {
                analyzeButton.setBackground(new Color(76, 175, 80));
            }
        });
        buttonPanel.add(analyzeButton);

        JButton clearButton = new JButton("Clear");
        clearButton.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        clearButton.setPreferredSize(new Dimension(100, 45));
        clearButton.setBackground(new Color(158, 158, 158));
        clearButton.setForeground(Color.WHITE);
        clearButton.setBorderPainted(false);
        clearButton.setFocusPainted(false);
        clearButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        clearButton.addActionListener(e -> clearFields());
        buttonPanel.add(clearButton);

        panel.add(buttonPanel, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel createResultsPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BorderLayout(0, 10));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(220, 220, 220), 1),
            BorderFactory.createEmptyBorder(20, 20, 20, 20)
        ));

        // Title
        JLabel titleLabel = new JLabel("📊 Analysis Results");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        titleLabel.setForeground(new Color(33, 150, 243));
        panel.add(titleLabel, BorderLayout.NORTH);

        // Results Panel
        JPanel resultsContent = new JPanel();
        resultsContent.setLayout(new BorderLayout(0, 15));
        resultsContent.setBackground(Color.WHITE);

        // Result Label (Verdict)
        resultLabel = new JLabel("Awaiting analysis...");
        resultLabel.setFont(new Font("Segoe UI", Font.BOLD, 20));
        resultLabel.setForeground(new Color(100, 100, 100));
        resultLabel.setHorizontalAlignment(SwingConstants.CENTER);
        resultLabel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(200, 200, 200)),
            BorderFactory.createEmptyBorder(20, 10, 20, 10)
        ));
        resultsContent.add(resultLabel, BorderLayout.NORTH);

        // Analysis Text Area
        analysisTextArea = new JTextArea();
        analysisTextArea.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        analysisTextArea.setLineWrap(true);
        analysisTextArea.setWrapStyleWord(true);
        analysisTextArea.setEditable(false);
        analysisTextArea.setBackground(new Color(250, 250, 250));
        analysisTextArea.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        analysisTextArea.setText("Enter news text and click 'Analyze News' to get AI-powered verification results.");

        JScrollPane scrollPane = new JScrollPane(analysisTextArea);
        scrollPane.setBorder(BorderFactory.createLineBorder(new Color(200, 200, 200)));
        resultsContent.add(scrollPane, BorderLayout.CENTER);

        panel.add(resultsContent, BorderLayout.CENTER);

        return panel;
    }

    private JPanel createFooterPanel() {
        JPanel footerPanel = new JPanel(new BorderLayout());
        footerPanel.setBackground(Color.WHITE);
        footerPanel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(220, 220, 220)),
            BorderFactory.createEmptyBorder(10, 20, 10, 20)
        ));

        // Status Label
        statusLabel = new JLabel("Ready");
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        footerPanel.add(statusLabel, BorderLayout.WEST);

        // Progress Bar
        progressBar = new JProgressBar();
        progressBar.setVisible(false);
        progressBar.setPreferredSize(new Dimension(200, 15));
        footerPanel.add(progressBar, BorderLayout.EAST);

        return footerPanel;
    }

    private void analyzeNews() {
        String newsText = newsTextArea.getText().trim();
        
        if (newsText.isEmpty()) {
            JOptionPane.showMessageDialog(this, 
                "Please enter news text to analyze", 
                "Input Required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (newsText.length() < 50) {
            JOptionPane.showMessageDialog(this, 
                "Please enter at least 50 characters for better analysis", 
                "Input Too Short", JOptionPane.WARNING_MESSAGE);
            return;
        }

        // Disable button and show progress
        analyzeButton.setEnabled(false);
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);
        statusLabel.setText("Analyzing with Gemini AI...");
        resultLabel.setText("⏳ Analyzing...");
        resultLabel.setForeground(new Color(255, 152, 0));
        analysisTextArea.setText("Please wait while we analyze the news article using Google Gemini AI...");

        // Perform analysis in background thread
        SwingWorker<String, Void> worker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                GeminiAPIService.AnalysisResult result = GeminiAPIService.analyzeNews(newsText);
                StringBuilder sb = new StringBuilder();
                sb.append("VERDICT: ").append(result.getVerdict()).append("\n");
                sb.append("CONFIDENCE: ").append(String.format("%.0f%%", result.getConfidence())).append("\n\n");
                sb.append("REASONING:\n").append(result.getReasoning()).append("\n\n");
                if (result.getRedFlags() != null && !result.getRedFlags().isEmpty()) {
                    sb.append("RED FLAGS:\n").append(result.getRedFlags()).append("\n");
                }
                sb.append("RECOMMENDATION:\n").append(result.getRecommendation());
                return sb.toString();
            }

            @Override
            protected void done() {
                try {
                    String result = get();
                    displayResults(result);
                } catch (Exception e) {
                    JOptionPane.showMessageDialog(DashboardUI.this, 
                        "Analysis failed: " + e.getMessage(), 
                        "Error", JOptionPane.ERROR_MESSAGE);
                    resetUI();
                } finally {
                    analyzeButton.setEnabled(true);
                    progressBar.setVisible(false);
                    statusLabel.setText("Ready");
                }
            }
        };

        worker.execute();
    }

    private void displayResults(String result) {
        analysisTextArea.setText(result);

        // Determine verdict based on result
        String lowerResult = result.toLowerCase();
        if (lowerResult.contains("fake") || lowerResult.contains("false") || 
            lowerResult.contains("misinformation") || lowerResult.contains("not credible")) {
            resultLabel.setText("⚠️ LIKELY FAKE NEWS");
            resultLabel.setForeground(new Color(244, 67, 54));
            resultLabel.setBackground(new Color(255, 235, 238));
        } else if (lowerResult.contains("real") || lowerResult.contains("true") || 
                   lowerResult.contains("credible") || lowerResult.contains("legitimate")) {
            resultLabel.setText("✓ LIKELY REAL NEWS");
            resultLabel.setForeground(new Color(76, 175, 80));
            resultLabel.setBackground(new Color(232, 245, 233));
        } else {
            resultLabel.setText("⚡ UNCERTAIN / NEEDS VERIFICATION");
            resultLabel.setForeground(new Color(255, 152, 0));
            resultLabel.setBackground(new Color(255, 243, 224));
        }
        
        resultLabel.setOpaque(true);
    }

    private void clearFields() {
        newsTextArea.setText("");
        resultLabel.setText("Awaiting analysis...");
        resultLabel.setForeground(new Color(100, 100, 100));
        resultLabel.setOpaque(false);
        analysisTextArea.setText("Enter news text and click 'Analyze News' to get AI-powered verification results.");
        statusLabel.setText("Ready");
    }

    private void resetUI() {
        resultLabel.setText("Analysis Failed");
        resultLabel.setForeground(new Color(244, 67, 54));
        analysisTextArea.setText("Failed to analyze the news. Please check your API key and try again.");
    }

    private void logout() {
        int choice = JOptionPane.showConfirmDialog(this, 
            "Are you sure you want to logout?", 
            "Confirm Logout", JOptionPane.YES_NO_OPTION);
        
        if (choice == JOptionPane.YES_OPTION) {
            SwingUtilities.invokeLater(() -> {
                new LoginUI().setVisible(true);
                dispose();
            });
        }
    }

    private void setDesign() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
