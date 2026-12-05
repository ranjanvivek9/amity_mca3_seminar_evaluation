/** A low-complexity example for the controlled demonstration corpus. */
public class CleanExample {
    public String greeting(String name) {
        if (name == null || name.isBlank()) {
            return "Hello";
        }
        return "Hello, " + name.trim();
    }
}
