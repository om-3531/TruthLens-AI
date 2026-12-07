package com.fakenews;

import com.fakenews.ui.LoginUI;

import javax.swing.*;

/**
 * Main entry point for the Fake News Detector application
 * This application uses Google Gemini AI to detect fake news
 */
public class Main {
    public static void main(String[] args) {
        // Set system look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Launch the application on the Event Dispatch Thread
        SwingUtilities.invokeLater(() -> {
            LoginUI loginUI = new LoginUI();
            loginUI.setVisible(true);
        });
    }
}
