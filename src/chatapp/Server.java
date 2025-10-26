package chatapp;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Server {
    private static final int PORT = 12345;
    private static Map<String, ClientHandler> clients = new ConcurrentHashMap<>();

    public static void main(String[] args) throws Exception {
        ServerSocket serverSocket = new ServerSocket(PORT);
        System.out.println("[Server] Listening on port " + PORT);

        while (true) {
            Socket socket = serverSocket.accept();
            System.out.println("[Server] Client connected: " + socket);

            try {
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

                String line = in.readLine();

                if (line == null || !line.startsWith("REGISTER:")) {
                    out.println("[Error] Invalid registration format");
                    socket.close();
                    continue;
                }

               
                String[] parts = line.split(":", 3);
                if (parts.length < 3) {
                    out.println("[Error] Invalid registration format");
                    socket.close();
                    continue;
                }

                String username = parts[1];
                String publicKey = parts[2];
                
                ClientHandler newHandler = new ClientHandler(socket, username, publicKey, clients);
                ClientHandler existing = clients.putIfAbsent(username, newHandler);
                if (existing != null) {
                    out.println("[Error] Username already taken");
                    socket.close();
                    continue;
                }

                newHandler.start();
                System.out.println("[Server] " + line.substring(9) + " registered");

            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}
