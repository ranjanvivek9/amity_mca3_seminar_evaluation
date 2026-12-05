package edu.minorproject.analyzer;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.nio.file.Path;

public final class Main {
    private Main() { }

    public static void main(String[] args) {
        if (args.length >= 2 && args[0].equals("--scan")) {
            runCommandLineScan(args);
            return;
        }
        Path root = Path.of(System.getProperty("user.dir"));
        try {
            Path location = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (location.toString().endsWith(".jar") && location.getParent() != null && location.getParent().getParent() != null) {
                root = location.getParent().getParent();
            }
        } catch (Exception ignored) { }
        final Path appRoot = root;
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (Exception ignored) { }
            new MainFrame(appRoot).setVisible(true);
        });
    }

    private static void runCommandLineScan(String[] args) {
        try {
            ScanResult result = new AnalyzerEngine().scan(Path.of(args[1]));
            System.out.printf(java.util.Locale.ROOT,
                    "Project=%s Files=%d Parsed=%d LOC=%d Methods=%d Findings=%d Time=%.2f s%n",
                    result.getProjectName(), result.getJavaFiles(), result.getParsedFiles(), result.getLinesOfCode(),
                    result.getMethods(), result.getFindings().size(), result.getElapsed().toNanos()/1_000_000_000.0);
            for (Finding f : result.getFindings())
                System.out.printf("%s\t%s\t%s:%d\t%s\t%s%n", f.getSeverity(), f.getRuleId(), f.getFile(), f.getLine(), f.getElement(), f.getMessage());
            for (Finding.Severity severity : Finding.Severity.values())
                System.out.println(severity + "=" + result.count(severity));
            if (args.length >= 4 && args[2].equals("--csv")) ReportExporter.writeCsv(result, Path.of(args[3]));
        } catch (Exception ex) {
            System.err.println("Scan failed: " + ex.getMessage());
            System.exit(2);
        }
    }
}
