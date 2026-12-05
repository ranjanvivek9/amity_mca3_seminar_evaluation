package edu.minorproject.analyzer;

import java.time.Duration;
import java.util.List;

public final class ScanResult {
    private final String projectName;
    private final int javaFiles;
    private final int parsedFiles;
    private final int syntaxErrors;
    private final int linesOfCode;
    private final int methods;
    private final Duration elapsed;
    private final List<Finding> findings;

    public ScanResult(String projectName, int javaFiles, int parsedFiles, int syntaxErrors,
                      int linesOfCode, int methods, Duration elapsed, List<Finding> findings) {
        this.projectName = projectName;
        this.javaFiles = javaFiles;
        this.parsedFiles = parsedFiles;
        this.syntaxErrors = syntaxErrors;
        this.linesOfCode = linesOfCode;
        this.methods = methods;
        this.elapsed = elapsed;
        this.findings = List.copyOf(findings);
    }

    public String getProjectName() { return projectName; }
    public int getJavaFiles() { return javaFiles; }
    public int getParsedFiles() { return parsedFiles; }
    public int getSyntaxErrors() { return syntaxErrors; }
    public int getLinesOfCode() { return linesOfCode; }
    public int getMethods() { return methods; }
    public Duration getElapsed() { return elapsed; }
    public List<Finding> getFindings() { return findings; }

    public long count(Finding.Severity severity) {
        return findings.stream().filter(f -> f.getSeverity() == severity).count();
    }
}
