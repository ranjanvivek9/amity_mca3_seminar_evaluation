import java.security.MessageDigest;

/** Deliberately vulnerable patterns for local rule demonstration only. */
public class SecurityPatterns {
    private String apiPassword = "demo-unsafe-value-123";

    public String findUser(String userInput) {
        String query = "SELECT * FROM users WHERE name = '" + userInput + "'";
        return query;
    }

    public void run(String command) throws Exception {
        Runtime.getRuntime().exec(command);
    }

    public byte[] digest(byte[] input) throws Exception {
        return MessageDigest.getInstance("MD5").digest(input);
    }
}
