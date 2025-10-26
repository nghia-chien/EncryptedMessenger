package chatapp.gui;

import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;

public class ChatClientGUI extends JFrame {
    private DefaultListModel<String> userListModel = new DefaultListModel<>();
    private JList<String> userList = new JList<>(userListModel);
    private JPanel chatPanelContainer;
    private CardLayout cardLayout;
    private Map<String, JTextPane> chatPanels = new HashMap<>();
    private String currentUser = null;

    private JTextField txtReceiver;
    private JTextField txtInput;
    private JButton btnSend;
    private JButton btnSendFile;

    private ActionListener sendAction;
    private ActionListener sendFileAction;

    public ChatClientGUI(String username) {
        setTitle("Encrypted Messenger - " + username);
        setSize(800, 500);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        initUI();
    }

    private void initUI() {
        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.setBackground(Color.WHITE);
        leftPanel.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Color.LIGHT_GRAY));

        JLabel lblUsers = new JLabel("Conversations", SwingConstants.CENTER);
        lblUsers.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lblUsers.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));
        leftPanel.add(lblUsers, BorderLayout.NORTH);

        userList.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        userList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        userList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                String selected = userList.getSelectedValue();
                if (selected != null) {
                    switchToUser(selected);
                    txtReceiver.setText(selected);
                }
            }
        });
        JScrollPane userScroll = new JScrollPane(userList);
        leftPanel.add(userScroll, BorderLayout.CENTER);

        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.setBackground(new Color(245, 245, 245));

        // Receiver
        JPanel receiverPanel = new JPanel(new BorderLayout());
        JLabel lblReceiver = new JLabel("Receiver: ");
        txtReceiver = new JTextField();
        receiverPanel.add(lblReceiver, BorderLayout.WEST);
        receiverPanel.add(txtReceiver, BorderLayout.CENTER);
        receiverPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        rightPanel.add(receiverPanel, BorderLayout.NORTH);

        // Chat panel container
        cardLayout = new CardLayout();
        chatPanelContainer = new JPanel(cardLayout);
        rightPanel.add(chatPanelContainer, BorderLayout.CENTER);

        // Input area
        txtInput = new JTextField();
        btnSend = new JButton("Send");
        btnSendFile = new JButton("📎");
        JPanel inputPanel = new JPanel(new BorderLayout(5, 5));
        inputPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 10, 10));
        inputPanel.add(txtInput, BorderLayout.CENTER);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        btnPanel.add(btnSendFile);
        btnPanel.add(btnSend);
        inputPanel.add(btnPanel, BorderLayout.EAST);

        rightPanel.add(inputPanel, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        split.setDividerLocation(200);
        split.setResizeWeight(0);
        split.setDividerSize(2);
        add(split, BorderLayout.CENTER);
    }


    public void addUser(String username) {
        SwingUtilities.invokeLater(() -> {
            if (!chatPanels.containsKey(username)) {
                JTextPane pane = createChatPane();
                JScrollPane scroll = new JScrollPane(pane);
                chatPanelContainer.add(scroll, username);
                chatPanels.put(username, pane);
                userListModel.addElement(username);
            }
            chatPanelContainer.revalidate();
            chatPanelContainer.repaint();
        });
    }

    public void switchToUser(String username) {
        if (chatPanels.containsKey(username)) {
            cardLayout.show(chatPanelContainer, username);
            currentUser = username;
        }
    }

    public void appendMessage(String from, String msg, boolean isYou) {
        if (from == null || msg == null) return;

        SwingUtilities.invokeLater(() -> {
            JTextPane pane = chatPanels.get(from);
            if (pane == null) {
                pane = createChatPane();
                JScrollPane scroll = new JScrollPane(pane);
                chatPanelContainer.add(scroll, from);
                chatPanels.put(from, pane);
                userListModel.addElement(from);
            }

            StyledDocument doc = pane.getStyledDocument();

            SimpleAttributeSet left = new SimpleAttributeSet();
            StyleConstants.setAlignment(left, StyleConstants.ALIGN_LEFT);
            StyleConstants.setForeground(left, Color.BLACK);

            SimpleAttributeSet right = new SimpleAttributeSet();
            StyleConstants.setAlignment(right, StyleConstants.ALIGN_RIGHT);
            StyleConstants.setForeground(right, new Color(0, 0, 80));

            try {
                int len = doc.getLength();
                doc.insertString(len, msg + "\n", isYou ? right : left);
                doc.setParagraphAttributes(len, msg.length(), isYou ? right : left, false);
            } catch (BadLocationException e) {
                e.printStackTrace();
            }

            if (from.equals(currentUser)) {
                pane.setCaretPosition(pane.getDocument().getLength());
            }
        });
    }

    public void showSystemMessage(String user, String message) {
        SwingUtilities.invokeLater(() -> {
            JTextPane pane = chatPanels.get(user);
            if (pane == null) {
                addUser(user);
                pane = chatPanels.get(user);
            }
            StyledDocument doc = pane.getStyledDocument();
            SimpleAttributeSet center = new SimpleAttributeSet();
            StyleConstants.setAlignment(center, StyleConstants.ALIGN_CENTER);
            StyleConstants.setForeground(center, Color.GRAY);
            StyleConstants.setItalic(center, true);
            try {
                doc.insertString(doc.getLength(), "\n[System] " + message + "\n", center);
                doc.setParagraphAttributes(doc.getLength(), message.length(), center, false);
            } catch (BadLocationException e) {
                e.printStackTrace();
            }
        });
    }

    public void setSendAction(ActionListener listener) {
        this.sendAction = e -> {
            String to = getReceiver();
            String msg = getInputText();
            if (to.isEmpty() || msg.isEmpty()) return;

            if (!userListModel.contains(to)) addUser(to);

            listener.actionPerformed(e);
            clearInput();
            switchToUser(to);
        };
        btnSend.addActionListener(this.sendAction);
        txtInput.addActionListener(this.sendAction);
    }

    public void setSendFileAction(ActionListener listener) {
        this.sendFileAction = listener;
        btnSendFile.addActionListener(listener);
    }

    private JTextPane createChatPane() {
        JTextPane pane = new JTextPane();
        pane.setEditable(false);
        pane.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        pane.setBackground(Color.WHITE);
        return pane;
    }

    public String getReceiver() {
        return txtReceiver.getText().trim();
    }

    public String getInputText() {
        return txtInput.getText().trim();
    }

    public void clearInput() {
        txtInput.setText("");
    }

    public void removeUser(String username) {
        SwingUtilities.invokeLater(() -> {
            userListModel.removeElement(username);
            chatPanels.remove(username);
        });
    }
}
