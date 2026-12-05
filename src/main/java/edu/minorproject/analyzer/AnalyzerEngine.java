package edu.minorproject.analyzer;

import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Parses source only; it does not type-check, compile, or execute the scanned project. */
public final class AnalyzerEngine {
    private static final long MAX_FILE_BYTES = 1024L * 1024L;
    private static final int MAX_JAVA_FILES = 1000;
    private static final Set<String> SKIP_DIRS = Set.of(".git", "target", "build", "out", "node_modules", ".idea", ".gradle");
    private final List<Finding> findings = new ArrayList<>();
    private int parsedFiles;
    private int syntaxErrors;
    private int lineCount;
    private int methodCount;

    public ScanResult scan(Path requestedRoot) throws IOException {
        if (requestedRoot == null || !Files.isDirectory(requestedRoot)) {
            throw new IOException("Choose an existing project folder.");
        }
        Path root = requestedRoot.toRealPath();
        List<Path> sources = collectSources(root);
        if (sources.isEmpty()) throw new IOException("No Java source files were found in this folder.");
        if (sources.size() > MAX_JAVA_FILES) {
            throw new IOException("This local version supports up to " + MAX_JAVA_FILES + " Java files per scan.");
        }

        long start = System.nanoTime();
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IOException("A JDK is required. A JRE alone cannot parse Java source.");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = manager.getJavaFileObjectsFromPaths(sources);
            JavacTask task = (JavacTask) compiler.getTask(null, manager, diagnostics,
                    List.of("-proc:none", "-Xlint:none"), null, units);
            Trees trees = Trees.instance(task);
            Set<Path> accepted = new HashSet<>();
            for (Path source : sources) {
                try {
                    if (Files.size(source) <= MAX_FILE_BYTES) {
                        try (Stream<String> lines = Files.lines(source, StandardCharsets.UTF_8)) {
                            lineCount += (int) lines.filter(s -> !s.isBlank()).count();
                        }
                        accepted.add(source.toRealPath());
                    }
                } catch (IOException ignored) {
                    // A file that becomes unreadable between discovery and parsing is skipped.
                }
            }
            for (CompilationUnitTree unit : task.parse()) {
                Path file;
                try { file = Path.of(unit.getSourceFile().toUri()).toRealPath(); }
                catch (Exception e) { continue; }
                if (!accepted.contains(file)) continue;
                parsedFiles++;
                String relative = root.relativize(file).toString().replace('\\', '/');
                new QualityScanner(relative, unit, trees.getSourcePositions(), unit.getLineMap()).scan(unit, null);
            }
            for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
                if (diagnostic.getKind() != Diagnostic.Kind.ERROR || diagnostic.getSource() == null) continue;
                Path file;
                try { file = Path.of(diagnostic.getSource().toUri()).toRealPath(); }
                catch (Exception e) { continue; }
                if (!accepted.contains(file)) continue;
                syntaxErrors++;
                String relative = root.relativize(file).toString().replace('\\', '/');
                findings.add(new Finding("SOURCE_PARSE_ERROR", Finding.Severity.MEDIUM, Finding.Category.PARSING,
                        relative, diagnostic.getLineNumber(), "", "The Java parser reported a syntax error.",
                        "Correct the syntax error and scan again. This scan parses source only and does not check dependencies.", "High"));
            }
        }
        findings.sort(Comparator.comparingInt((Finding f) -> severityOrder(f.getSeverity()))
                .thenComparing(Finding::getFile, String.CASE_INSENSITIVE_ORDER)
                .thenComparingLong(Finding::getLine)
                .thenComparing(Finding::getRuleId));
        return new ScanResult(root.getFileName() == null ? root.toString() : root.getFileName().toString(),
                sources.size(), parsedFiles, syntaxErrors, lineCount, methodCount,
                java.time.Duration.ofNanos(System.nanoTime() - start), findings);
    }

    private static int severityOrder(Finding.Severity severity) {
        return switch (severity) { case HIGH -> 0; case MEDIUM -> 1; case LOW -> 2; case INFO -> 3; };
    }

    private List<Path> collectSources(Path root) throws IOException {
        List<Path> result = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (!dir.equals(root) && SKIP_DIRS.contains(dir.getFileName().toString())) return FileVisitResult.SKIP_SUBTREE;
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (attrs.isRegularFile() && file.getFileName().toString().endsWith(".java") && attrs.size() <= MAX_FILE_BYTES) result.add(file);
                return FileVisitResult.CONTINUE;
            }
        });
        result.sort(Comparator.comparing(Path::toString, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private final class QualityScanner extends TreePathScanner<Void, Void> {
        private final String file;
        private final CompilationUnitTree unit;
        private final com.sun.source.tree.LineMap lineMap;
        private final SourcePositions positions;
        private final Deque<MethodFrame> methods = new ArrayDeque<>();

        QualityScanner(String file, CompilationUnitTree unit,
                       SourcePositions positions,
                       com.sun.source.tree.LineMap lineMap) {
            this.file = file; this.unit = unit; this.positions = positions; this.lineMap = lineMap;
        }

        private long line(Tree tree) {
            long pos = positions.getStartPosition(unit, tree);
            return pos < 0 ? 1 : Math.max(1, lineMap.getLineNumber(pos));
        }

        private void add(String id, Finding.Severity severity, Finding.Category category, Tree node,
                         String element, String message, String recommendation, String confidence) {
            findings.add(new Finding(id, severity, category, file, line(node), element, message, recommendation, confidence));
        }

        private void decision() {
            if (!methods.isEmpty()) methods.peek().decisions++;
            if (!methods.isEmpty()) methods.peek().maxNesting = Math.max(methods.peek().maxNesting, controlAncestors());
        }

        private int controlAncestors() {
            int count = 0;
            for (TreePath p = getCurrentPath(); p != null && !(p.getLeaf() instanceof MethodTree); p = p.getParentPath()) {
                if (isControl(p.getLeaf())) count++;
            }
            return count;
        }

        private boolean isControl(Tree t) {
            return t instanceof IfTree || t instanceof ForLoopTree || t instanceof EnhancedForLoopTree
                    || t instanceof WhileLoopTree || t instanceof DoWhileLoopTree || t instanceof SwitchTree
                    || t instanceof CaseTree || t instanceof CatchTree || t instanceof ConditionalExpressionTree
                    || t instanceof TryTree;
        }

        @Override public Void visitMethod(MethodTree node, Void unused) {
            if (node.getBody() == null) return super.visitMethod(node, unused);
            long start = positions.getStartPosition(unit, node);
            long end = positions.getEndPosition(unit, node);
            long firstLine = line(node);
            long lastLine = end < 0 ? firstLine : Math.max(firstLine, lineMap.getLineNumber(Math.max(start, end - 1)));
            MethodFrame frame = new MethodFrame(node.getName().toString(), firstLine, lastLine);
            methods.push(frame); methodCount++;
            super.visitMethod(node, unused);
            methods.pop();
            long length = frame.endLine - frame.startLine + 1;
            if (length > 50) add("LONG_METHOD", Finding.Severity.MEDIUM, Finding.Category.MAINTAINABILITY,
                    node, frame.name, "Method spans " + length + " source lines (configured threshold: 50).",
                    "Split the method into smaller, cohesive operations and keep behavior covered by focused checks.", "Medium");
            if (frame.decisions + 1 >= 10) add("HIGH_COMPLEXITY", Finding.Severity.MEDIUM, Finding.Category.MAINTAINABILITY,
                    node, frame.name, "Approximate cyclomatic complexity is " + (frame.decisions + 1) + " (configured threshold: 10).",
                    "Consider simplifying branches or extracting cohesive methods. Review the method in context before refactoring.", "Medium");
            if (frame.maxNesting > 4) add("DEEP_NESTING", Finding.Severity.LOW, Finding.Category.MAINTAINABILITY,
                    node, frame.name, "Control flow is nested at least " + frame.maxNesting + " levels deep (configured threshold: 4).",
                    "Consider guard clauses or smaller helper methods where that improves readability.", "Medium");
            return null;
        }

        @Override public Void visitIf(IfTree node, Void unused) { decision(); return super.visitIf(node, unused); }
        @Override public Void visitForLoop(ForLoopTree node, Void unused) { decision(); return super.visitForLoop(node, unused); }
        @Override public Void visitEnhancedForLoop(EnhancedForLoopTree node, Void unused) { decision(); return super.visitEnhancedForLoop(node, unused); }
        @Override public Void visitWhileLoop(WhileLoopTree node, Void unused) { decision(); return super.visitWhileLoop(node, unused); }
        @Override public Void visitDoWhileLoop(DoWhileLoopTree node, Void unused) { decision(); return super.visitDoWhileLoop(node, unused); }
        @Override public Void visitSwitch(SwitchTree node, Void unused) { decision(); return super.visitSwitch(node, unused); }
        @Override public Void visitCase(CaseTree node, Void unused) { decision(); return super.visitCase(node, unused); }
        @Override public Void visitCatch(CatchTree node, Void unused) {
            decision();
            String type = node.getParameter().getType().toString();
            if (node.getBlock().getStatements().isEmpty()) {
                add("EMPTY_CATCH", Finding.Severity.MEDIUM, Finding.Category.MAINTAINABILITY, node,
                        "catch " + type, "Catch block is empty and silently discards the exception.",
                        "Handle the exception, add meaningful context, or document why it is intentionally ignored.", "High");
            } else if (type.equals("Exception") || type.equals("Throwable")) {
                add("BROAD_CATCH", Finding.Severity.LOW, Finding.Category.MAINTAINABILITY, node,
                        "catch " + type, "Catch clause handles a broad exception type.",
                        "Catch the expected exception types where practical so unrelated failures remain visible.", "Medium");
            }
            return super.visitCatch(node, unused);
        }
        @Override public Void visitConditionalExpression(ConditionalExpressionTree node, Void unused) { decision(); return super.visitConditionalExpression(node, unused); }

        @Override public Void visitVariable(VariableTree node, Void unused) {
            String name = node.getName().toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            ExpressionTree init = node.getInitializer();
            if (init instanceof LiteralTree literal && literal.getValue() instanceof String value
                    && value.length() > 2 && (name.contains("password") || name.contains("passwd")
                    || name.contains("secret") || name.contains("apikey") || name.equals("token"))
                    && !isPlaceholder(value)) {
                add("HARDCODED_SECRET", Finding.Severity.HIGH, Finding.Category.SECURITY_PATTERN, node,
                        node.getName().toString(), "A sensitive-looking variable is initialized from a string literal. The value is hidden.",
                        "Remove credentials from source and load secrets from an appropriate local configuration or secret store.", "Medium");
            }
            if (node.getType() != null && node.getType().toString().equals("String") && init instanceof BinaryTree binary
                    && binary.getKind() == Tree.Kind.PLUS && containsSqlKeyword(init.toString())) {
                add("SQL_STRING_CONCAT", Finding.Severity.HIGH, Finding.Category.SECURITY_PATTERN, node,
                        node.getName().toString(), "SQL statement text appears to be combined with another expression.",
                        "Use a parameterized query and bind values separately. This heuristic does not trace data flow.", "Low");
            }
            return super.visitVariable(node, unused);
        }

        @Override public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            String call = node.getMethodSelect().toString();
            String lower = call.toLowerCase(Locale.ROOT);
            if (lower.contains("system.out") || lower.contains("system.err")) {
                add("CONSOLE_OUTPUT", Finding.Severity.INFO, Finding.Category.STYLE, node,
                        call, "Production source writes directly to the console.",
                        "Use the project's logging approach if this output is intended for production diagnostics.", "High");
            }
            if (call.endsWith(".exec") || call.equals("exec") || call.endsWith(".exec")) {
                add("COMMAND_EXEC", Finding.Severity.MEDIUM, Finding.Category.SECURITY_PATTERN, node,
                        call, "Source invokes a process-execution method.",
                        "Review whether arguments can contain untrusted input; prefer safe APIs and avoid shell-string construction.", "Medium");
            }
            if (call.toLowerCase(Locale.ROOT).endsWith("getinstance") && lower.contains("messagedigest")
                    && (node.getArguments().toString().contains("\"MD5\"") || node.getArguments().toString().contains("\"SHA-1\""))) {
                add("WEAK_DIGEST", Finding.Severity.MEDIUM, Finding.Category.SECURITY_PATTERN, node,
                        call, "MD5 or SHA-1 is requested as a message digest.",
                        "Use a currently approved cryptographic hash for the intended purpose; password storage requires a password-hashing scheme.", "High");
            }
            return super.visitMethodInvocation(node, unused);
        }

        @Override public Void visitNewClass(NewClassTree node, Void unused) {
            if (node.getIdentifier().toString().endsWith("ProcessBuilder")) {
                add("COMMAND_EXEC", Finding.Severity.MEDIUM, Finding.Category.SECURITY_PATTERN, node,
                        "ProcessBuilder", "Source constructs an operating-system process.",
                        "Review whether arguments can contain untrusted input and restrict executable/arguments explicitly.", "Medium");
            }
            return super.visitNewClass(node, unused);
        }

    }

    private static final Pattern SQL = Pattern.compile("(?is).*(\\bselect\\b|\\binsert\\b|\\bupdate\\b|\\bdelete\\b|\\bwhere\\b).*" );
    private static boolean containsSqlKeyword(String text) { return SQL.matcher(text).matches(); }
    private static boolean isPlaceholder(String value) {
        String s = value.toLowerCase(Locale.ROOT).trim();
        return s.isEmpty() || s.equals("test") || s.equals("example") || s.equals("dummy")
                || s.equals("changeme") || s.contains("placeholder") || s.startsWith("your_")
                || s.startsWith("replace_") || s.equals("secret");
    }

    private static final class MethodFrame {
        final String name; final long startLine; final long endLine; int decisions = 0; int maxNesting = 0;
        MethodFrame(String name, long startLine, long endLine) { this.name = name; this.startLine = startLine; this.endLine = endLine; }
    }
}
