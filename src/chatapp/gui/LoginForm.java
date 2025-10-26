package chatapp.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionListener;

import javax.swing.*;
import java.awt.*;
import chatapp.ClientGUI;

public class LoginForm extends JFrame {
    private JTextField txtUsername;
    private JButton btnConnect;

    public LoginForm() {
        setTitle("Encrypted Messenger - Login");
        setSize(300, 150);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        txtUsername = new JTextField();
        btnConnect = new JButton("Connect");

        setLayout(new BorderLayout(10, 10));
        add(new JLabel("Enter username:", SwingConstants.CENTER), BorderLayout.NORTH);
        add(txtUsername, BorderLayout.CENTER);
        add(btnConnect, BorderLayout.SOUTH);

        btnConnect.addActionListener(e -> {
            String username = txtUsername.getText().trim();
            
            if (username.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please enter a username!");
                return;
            }
            
            if (username.contains(":")) {
                JOptionPane.showMessageDialog(this,
                    "Username cannot contain ':' character. Please choose another name.",
                    "Invalid Username",
                    JOptionPane.WARNING_MESSAGE);
                return;
            }

            try {
                ClientGUI.startGUI(username);
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, 
                    "Connection failed: " + ex.getMessage(),
                    "Error",
                    JOptionPane.ERROR_MESSAGE);
                ex.printStackTrace();
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            LoginForm loginForm = new LoginForm();
            loginForm.setVisible(true);
            System.out.println("[DEBUG] LoginForm displayed");
        });
    }
}