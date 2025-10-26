package chatapp;

public class Message {
	public String type;    // "KEY_EXCHANGE", "MSG", "ACK"
    public String from;
    public String to;
    public String payload;
    public long timestamp;

    public Message(String type, String from, String to, String payload) {
        this.type = type;
        this.from = from;
        this.to = to;
        this.payload = payload;
        this.timestamp = System.currentTimeMillis();
    }
}