package chatapp;

import java.io.*;
import java.net.*;
import java.util.Map;
import java.nio.charset.StandardCharsets;

public class ClientHandler extends Thread {
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private String username;
    protected String publicKey;
    private Map<String, ClientHandler> clients;

    public ClientHandler(Socket socket, String username, String publicKey, Map<String, ClientHandler> clients) throws IOException {
        this.socket = socket;
        this.username = username;
        this.publicKey = publicKey;
        this.clients = clients;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    @Override
    public void run() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                // REQUEST_KEY:target
                if (line.startsWith("REQUEST_KEY:")) {
                    String[] parts = line.split(":", 2);
                    if (parts.length < 2 || parts[1].trim().isEmpty()) {
                        out.println("ERROR:BAD_REQUEST_KEY_FORMAT");
                        continue;
                    }
                    String targetName = parts[1].trim();
                    ClientHandler target = clients.get(targetName);
                    if (target != null) {
                        out.println("PUBKEY:" + targetName + ":" + target.publicKey);

                        target.sendMessage("PUBKEY:" + username + ":" + this.publicKey);
                        System.out.println("[Server] Shared public keys between " + username + " and " + targetName);
                    } else {
                        out.println("ERROR:USER_NOT_FOUND:" + targetName);
                    }
                    continue;
                }

                // PUBKEY messages should not be originated from clients to server; ignore if so
                if (line.startsWith("PUBKEY:")) {
                    // Defensive parse
                    String[] parts = line.split(":", 3);
                    if (parts.length < 3) {
                        out.println("ERROR:BAD_PUBKEY_FORMAT");
                        continue;
                    }
                    // ignore or log
                    System.out.println("[Server] Ignored client-pubkey line from " + username);
                    continue;
                }

                // MSG:recipient:base64cipher
                if (line.startsWith("MSG:")) {
                    String[] parts = line.split(":", 3);
                    if (parts.length < 3) {
                        out.println("ERROR:BAD_MSG_FORMAT");
                        continue;
                    }
                    String recipient = parts[1].trim();
                    String encryptedMsg = parts[2].trim();
                    if (recipient.isEmpty() || encryptedMsg.isEmpty()) {
                        out.println("ERROR:BAD_MSG_FIELDS");
                        continue;
                    }
                    ClientHandler target = clients.get(recipient);
                    if (target != null) {
                        target.sendMessage("MSG:" + username + ":" + encryptedMsg);
                    } else {
                        out.println("ERROR:USER_NOT_FOUND:" + recipient);
                    }
                    continue;
                }

                if (line.startsWith("FILE_META:") || line.startsWith("FILE_CHUNK:") || line.startsWith("FILE_END:")) {

                    if (line.startsWith("FILE_META:")) {
                        String[] parts = line.split(":", 6);
                        if (parts.length < 6) {
                            out.println("ERROR:BAD_FILE_META");
                            continue;
                        }
                        String recipient = parts[1].trim();
                        if (recipient.isEmpty()) { out.println("ERROR:BAD_FILE_META_RECIPIENT"); continue; }
                        ClientHandler target = clients.get(recipient);
                        if (target != null) {
                            // replace recipient with sender in forwarded frame
                            String forwarded = "FILE_META:" + username + ":" + parts[2] + ":" + parts[3] + ":" + parts[4] + ":" + parts[5];
                            target.sendMessage(forwarded);
                        } else {
                            out.println("ERROR:USER_NOT_FOUND:" + recipient);
                        }
                        continue;
                    } else if (line.startsWith("FILE_CHUNK:")) {
                        String[] parts = line.split(":", 3);
                        if (parts.length < 3) { out.println("ERROR:BAD_FILE_CHUNK"); continue; }
                        String recipient = parts[1].trim();
                        if (recipient.isEmpty()) { out.println("ERROR:BAD_FILE_CHUNK_RECIPIENT"); continue; }
                        ClientHandler target = clients.get(recipient);
                        if (target != null) {
                            String forwarded = "FILE_CHUNK:" + username + ":" + parts[2];
                            target.sendMessage(forwarded);
                        } else {
                            out.println("ERROR:USER_NOT_FOUND:" + recipient);
                        }
                        continue;
                    } else { // FILE_END:
                        String[] parts = line.split(":", 2);
                        if (parts.length < 2) { out.println("ERROR:BAD_FILE_END"); continue; }
                        String recipient = parts[1].trim();
                        if (recipient.isEmpty()) { out.println("ERROR:BAD_FILE_END_RECIPIENT"); continue; }
                        ClientHandler target = clients.get(recipient);
                        if (target != null) {
                            String forwarded = "FILE_END:" + username;
                            target.sendMessage(forwarded);
                        } else {
                            out.println("ERROR:USER_NOT_FOUND:" + recipient);
                        }
                        continue;
                    }
                }

                // Unknown command
                out.println("ERROR:UNKNOWN_COMMAND");
            }
        } catch (IOException e) {
            System.out.println("[Server] " + username + " disconnected (io)");
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
            clients.remove(username);
            System.out.println("[Server] " + username + " removed");
        }
    }

    // synchronized safe send
    protected void sendMessage(String msg) {
        synchronized (out) {
            out.println(msg);
        }
    }
}
