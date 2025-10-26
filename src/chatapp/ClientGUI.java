package chatapp;

import chatapp.gui.ChatClientGUI;
import javax.swing.*;

public class ClientGUI {
    private String username;
    private Client client; // Déclarer client ici
    private ChatClientGUI gui;

    private static final String SERVER = "10.240.123.121";
    private static final int PORT = 12345;

    public ClientGUI(String username) throws Exception {
        this.username = username;

        // 1. Créer l'interface graphique
        gui = new ChatClientGUI(username);
        gui.setVisible(true);

        // 2. Connecter au serveur avec la classe Client
        client = new Client(SERVER, PORT, username);
        client.startListening(gui);

        // 3. Configurer l'action d'envoi
        gui.setSendAction(e -> {	
            String to = gui.getReceiver();
            String msg = gui.getInputText();
            if (!to.isEmpty() && !msg.isEmpty()) {
                client.sendMessage(to, msg, gui);
                gui.clearInput();
            }
        });
        
        // 3b. Action gửi file
        gui.setSendFileAction(e -> {
            String to = gui.getReceiver();
            if (to.isEmpty()) {
                JOptionPane.showMessageDialog(gui, "Please enter Receiver username first");
                return;
            }
            JFileChooser chooser = new JFileChooser();
            int ret = chooser.showOpenDialog(gui);
            if (ret == JFileChooser.APPROVE_OPTION) {
                java.io.File f = chooser.getSelectedFile();
                client.sendFile(to, f, gui);
            }
        });
        
        // 4. Gérer la fermeture de la fenêtre
        gui.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        gui.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent windowEvent) {
                client.close();
            }
        });
    }
    public static void startGUI(String username) {
        SwingUtilities.invokeLater(() -> {
            try {
                new ClientGUI(username);
            } catch (Exception e) {
                JOptionPane.showMessageDialog(null, 
                    "Connection failed: " + e.getMessage(), 
                    "Error", 
                    JOptionPane.ERROR_MESSAGE);
                e.printStackTrace();
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            String username = JOptionPane.showInputDialog("Enter your username:");
            if (username != null && !username.trim().isEmpty()) {
                try {
                    new ClientGUI(username.trim());
                } catch (Exception e) {
                    JOptionPane.showMessageDialog(null, 
                        "Connection failed: " + e.getMessage(), 
                        "Error", 
                        JOptionPane.ERROR_MESSAGE);
                    e.printStackTrace();
                }
            }
        });
    }
}