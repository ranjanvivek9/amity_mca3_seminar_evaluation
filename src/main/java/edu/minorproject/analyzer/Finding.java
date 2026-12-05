package edu.minorproject.analyzer;

import java.util.Objects;

public final class Finding {
    public enum Severity { HIGH, MEDIUM, LOW, INFO }
    public enum Category { SECURITY_PATTERN, MAINTAINABILITY, STYLE, PARSING }

    private final String ruleId;
    private final Severity severity;
    private final Category category;
    private final String file;
    private final long line;
    private final String element;
    private final String message;
    private final String recommendation;
    private final String confidence;

    public Finding(String ruleId, Severity severity, Category category, String file, long line,
                   String element, String message, String recommendation, String confidence) {
        this.ruleId = Objects.requireNonNull(ruleId);
        this.severity = Objects.requireNonNull(severity);
        this.category = Objects.requireNonNull(category);
        this.file = Objects.requireNonNull(file);
        this.line = line;
        this.element = element == null ? "" : element;
        this.message = Objects.requireNonNull(message);
        this.recommendation = Objects.requireNonNull(recommendation);
        this.confidence = confidence == null ? "Medium" : confidence;
    }

    public String getRuleId() { return ruleId; }
    public Severity getSeverity() { return severity; }
    public Category getCategory() { return category; }
    public String getFile() { return file; }
    public long getLine() { return line; }
    public String getElement() { return element; }
    public String getMessage() { return message; }
    public String getRecommendation() { return recommendation; }
    public String getConfidence() { return confidence; }
}
