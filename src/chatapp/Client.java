package chatapp;

import chatapp.gui.ChatClientGUI;
import java.io.*;
import java.net.*;
import java.security.*;
import javax.crypto.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class Client {
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private KeyPair myKeyPair;
    private Map<String, SecretKey> sharedKeys = new HashMap<>();
    private Map<String, List<String>> pendingMessages = new HashMap<>();
    private Map<String, FileReceivingState> receivingFiles = new HashMap<>();
    private String username;

    public Client(String host, int port, String username) throws Exception {
        this.username = username;
        this.myKeyPair = CryptoUtils.generateECDHKeyPair();

        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

        // Gửi username + public key lên server
        String myPubKey = Base64.getEncoder().encodeToString(myKeyPair.getPublic().getEncoded());
        out.println("REGISTER:" + username + ":" + myPubKey);
    }

    public void startListening(ChatClientGUI gui) {
        new Thread(() -> {
            try {
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.trim().isEmpty()) continue;

                    if (line.startsWith("PUBKEY:")) {
                        handlePublicKey(line, gui);
                    } else if (line.startsWith("MSG:")) {
                        handleMessage(line, gui);
                    } else if (line.startsWith("FILE_META:")) {
                        handleFileMeta(line, gui);
                    } else if (line.startsWith("FILE_CHUNK:")) {
                        handleFileChunk(line, gui);
                    } else if (line.startsWith("FILE_END:")) {
                        handleFileEnd(line, gui);
                    } else if (line.startsWith("ERROR:")) {
                        gui.appendMessage("System", "[Server] " + line, false);
                        if (line.contains("USERNAME_TAKEN")) {
                            javax.swing.SwingUtilities.invokeLater(() -> {
                                javax.swing.JOptionPane.showMessageDialog(gui,
                                    "This username is already in use. Please restart and choose another.",
                                    "Login Error",
                                    javax.swing.JOptionPane.WARNING_MESSAGE);
                                gui.dispose();
                            });
                            close();
                            return;
                        }
                    }else {
                        gui.appendMessage("System", "[Server] " + line, false);
                    }
                }
            } catch (Exception e) {
                gui.appendMessage("System", "[Error] Connection lost: " + e.getMessage(), false);
            }
        }).start();
    }

    // ---------------- Handle Public Key ----------------
    private void handlePublicKey(String line, ChatClientGUI gui) throws Exception {
        String[] parts = line.split(":", 3);
        if (parts.length < 3) return;
        String peerUsername = parts[1].trim();
        String peerBase64 = parts[2].trim();

        if (peerUsername.isEmpty() || peerBase64.isEmpty()) {
            gui.appendMessage("System", "[Error] Invalid PUBKEY fields", false);
            return;
        }

        byte[] peerPubKeyBytes;
        try {
            peerPubKeyBytes = Base64.getDecoder().decode(peerBase64);
        } catch (IllegalArgumentException e) {
            gui.appendMessage("System", "[Error] Invalid PUBKEY base64", false);
            return;
        }

        SecretKey sharedKey;
        try {
            sharedKey = CryptoUtils.deriveSharedSecret(myKeyPair.getPrivate(), myKeyPair.getPublic().getEncoded(), peerPubKeyBytes);
        } catch (Exception ex) {
            gui.appendMessage("System", "[Error] Failed to derive shared key: " + ex.getMessage(), false);
            return;
        }

        sharedKeys.put(peerUsername, sharedKey);
        gui.addUser(peerUsername);
        System.out.println("[Client] Shared key established with " + peerUsername);

        // Send pending messages
        List<String> queued = pendingMessages.remove(peerUsername);
        if (queued != null) {
            for (String msg : queued) {
                try {
                    String encryptedMsg = CryptoUtils.encryptAESGCM(sharedKey, msg);
                    out.println("MSG:" + peerUsername + ":" + encryptedMsg);
                    gui.appendMessage(peerUsername, "You -> " + peerUsername + ": " + msg, true);
                } catch (Exception e) {
                    gui.appendMessage("System", "[Error] Failed to send queued msg: " + e.getMessage(), false);
                }
            }
        }
    }

    // ---------------- Handle Messages ----------------
    private void handleMessage(String line, ChatClientGUI gui) throws Exception {
        String[] parts = line.split(":", 3);
        if (parts.length < 3) return;
        String sender = parts[1].trim();
        String encryptedMsg = parts[2].trim();

        SecretKey sharedKey = sharedKeys.get(sender);
        if (sharedKey != null) {
            String decryptedMsg;
            try {
                decryptedMsg = CryptoUtils.decryptAESGCM(sharedKey, encryptedMsg);
            } catch (Exception e) {
                gui.appendMessage("System", "[Error] Failed decrypting message: " + e.getMessage(), false);
                return;
            }
            gui.addUser(sender);
            gui.appendMessage(sender, sender + ": " + decryptedMsg, false);
        } else {
            gui.appendMessage("System", "[Error] No shared key with " + sender, false);
        }
    }

    // ---------------- Handle File Transfer ----------------
    private static class FileReceivingState {
        public String sender;
        public String fileName;
        public long expectedSize;
        public String sha256;
        public ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    }

    private void handleFileMeta(String line, ChatClientGUI gui) {
        String[] parts = line.split(":", 6);
        if (parts.length < 6) return;
        String sender = parts[1].trim();
        String filename = parts[2];
        String sizeStr = parts[4];
        String sha = parts[5];
        FileReceivingState st = new FileReceivingState();
        st.sender = sender;
        st.fileName = filename;
        try { st.expectedSize = Long.parseLong(sizeStr); } catch (NumberFormatException ignored) { st.expectedSize = -1; }
        st.sha256 = sha;
        receivingFiles.put(sender + ":" + filename, st);
        gui.appendMessage(sender, "[File] Incoming from " + sender + ": " + filename + " (" + sizeStr + " bytes)", false);
    }

    private void handleFileChunk(String line, ChatClientGUI gui) throws Exception {
        String[] parts = line.split(":", 3);
        if (parts.length < 3) return;
        String sender = parts[1].trim();
        String b64 = parts[2].trim();
        SecretKey key = sharedKeys.get(sender);
        if (key == null) {
            gui.appendMessage(sender, "[Error] No shared key for file chunk from " + sender, false);
            return;
        }
        byte[] chunk;
        try {
            chunk = CryptoUtils.decryptBytesAESGCMFromBase64(key, b64);
        } catch (Exception e) {
            gui.appendMessage(sender, "[Error] Failed decrypting file chunk: " + e.getMessage(), false);
            return;
        }

        FileReceivingState st = null;
        for (Map.Entry<String, FileReceivingState> e : receivingFiles.entrySet()) {
            if (e.getValue().sender.equals(sender)) { st = e.getValue(); break; }
        }
        if (st == null) return;
        st.buffer.write(chunk, 0, chunk.length);
    }

    private void handleFileEnd(String line, ChatClientGUI gui) throws Exception {
        String[] parts = line.split(":", 2);
        if (parts.length < 2) return;
        String sender = parts[1].trim();
        FileReceivingState st = null;
        String keyName = null;
        for (Map.Entry<String, FileReceivingState> e : receivingFiles.entrySet()) {
            if (e.getValue().sender.equals(sender)) { st = e.getValue(); keyName = e.getKey(); break; }
        }
        if (st == null) return;
        receivingFiles.remove(keyName);
        byte[] data = st.buffer.toByteArray();
        if (st.expectedSize >= 0 && data.length != st.expectedSize) {
            gui.appendMessage(sender, "[File] Size mismatch for " + st.fileName + " from " + sender, false);
        }
        final FileReceivingState stFinal = st;
        javax.swing.SwingUtilities.invokeLater(() -> {
            javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
            chooser.setSelectedFile(new java.io.File(stFinal.fileName));
            int ret = chooser.showSaveDialog(null);
            if (ret == javax.swing.JFileChooser.APPROVE_OPTION) {
                java.io.File f = chooser.getSelectedFile();
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(f)) {
                    fos.write(data);
                    gui.appendMessage(sender, "[File] Saved to " + f.getAbsolutePath(), false);
                } catch (IOException ex) {
                    gui.appendMessage(sender, "[Error] Failed to save file: " + ex.getMessage(), false);
                }
            } else {
                gui.appendMessage(sender, "[File] Save canceled for " + stFinal.fileName, false);
            }
        });
    }

    // ---------------- Sending Message ----------------
    public void sendMessage(String to, String msg, ChatClientGUI gui) {
        try {
            if (to.contains(":")) {
                gui.appendMessage("System", "[Error] Username cannot contain ':'", false);
                return;
            }

            SecretKey sharedKey = sharedKeys.get(to);
            if (sharedKey == null) {
                out.println("REQUEST_KEY:" + to);
                pendingMessages.computeIfAbsent(to, k -> new ArrayList<>()).add(msg);
                gui.appendMessage("System", "[Info] Requesting key from " + to + "...", false);

                // --- Bắt đầu timeout 10s ---
                new Thread(() -> {
                    try {
                        Thread.sleep(10000);
                        if (!sharedKeys.containsKey(to)) {
                            gui.appendMessage("System", "[Warning] Key exchange with " + to + " timed out. User may be offline.", false);
                            pendingMessages.remove(to);
                        }
                    } catch (InterruptedException ignored) {}
                }).start();
                gui.addUser(to);
                return;
            }

            // Đã có key -> gửi tin mã hóa
            String encryptedMsg = CryptoUtils.encryptAESGCM(sharedKey, msg);
            out.println("MSG:" + to + ":" + encryptedMsg);
            gui.appendMessage(to, "You -> " + to + ": " + msg, true);
        } catch (Exception e) {
            gui.appendMessage("System", "[Error] Failed to encrypt: " + e.getMessage(), false);
        }
    }

    // ---------------- Sending File ----------------
    public void sendFile(String to, java.io.File file, ChatClientGUI gui) {
        try {
            SecretKey key = sharedKeys.get(to);
            if (key == null) {
                out.println("REQUEST_KEY:" + to);
                gui.appendMessage("System", "[Info] Requesting key from " + to + " for file...", false);
                return;
            }
            String fileName = file.getName();
            long size = file.length();
            String sha256 = computeFileSha256(file);
            out.println("FILE_META:" + to + ":" + fileName + ":application/octet-stream:" + size + ":" + sha256);

            try (FileInputStream fis = new FileInputStream(file)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = fis.read(buf)) != -1) {
                    byte[] slice = Arrays.copyOf(buf, n);
                    String enc = CryptoUtils.encryptBytesAESGCMToBase64(key, slice);
                    out.println("FILE_CHUNK:" + to + ":" + enc);
                }
            }
            out.println("FILE_END:" + to);
            gui.appendMessage(to, "[File] Sent \"" + fileName + "\" to " + to, true);
        } catch (Exception e) {
            gui.appendMessage("System", "[Error] File send failed: " + e.getMessage(), false);
        }
    }

    // ---------------- Helper ----------------
    private static String computeFileSha256(File file) {
        try (FileInputStream fis = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = fis.read(buf)) != -1) {
                md.update(buf, 0, n);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public void close() {
        try {
            if (socket != null) socket.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
