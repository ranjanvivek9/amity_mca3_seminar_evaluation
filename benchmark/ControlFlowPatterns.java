import java.io.IOException;

/** Deliberately contains control-flow and output patterns for rule demonstration. */
public class ControlFlowPatterns {
    public void nested(int a, int b, int c, int d, int e) {
        if (a > 0) {
            if (b > 0) {
                if (c > 0) {
                    if (d > 0) {
                        if (e > 0) {
                            System.out.println("deeply nested");
                        }
                    }
                }
            }
        }
    }

    public void emptyCatch() {
        try {
            throw new IOException();
        } catch (IOException ignored) {
        }
    }

    public void broadCatch() {
        try {
            Integer.parseInt("not-a-number");
        } catch (Exception ex) {
            String failure = ex.getMessage();
        }
    }
}
