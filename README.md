# Local Java Project Quality and Security Analyzer

An offline Java desktop application for scanning Java source folders. It parses source with the JDK compiler tree API, calculates simple maintainability measures, and reports a small set of explainable code-quality and security-pattern findings.

The application does not compile or execute scanned projects, connect to AWS, upload source code, or claim to replace a professional security review. Findings are heuristics for review and can include false positives or miss issues.

## Run locally

Requirements: a JDK 17 or newer (the project uses the Java compiler tree API).

On Windows, run `run-local.bat`. Or from PowerShell:

```powershell
.
build.ps1 -Run
```

The script locates `javac` through `JAVA_HOME` or `PATH`, compiles the app, and launches the desktop window. No Maven downloads or AWS account are required.

## Use

1. Choose a folder containing Java source files.
2. Select **Scan project**.
3. Filter findings by severity or category, select a row to read its explanation and suggested action, and export CSV or HTML.

The scanner walks source folders only; it skips common generated and version-control folders (`.git`, `target`, `build`, `out`, and `node_modules`). It parses source without type checking, annotation processing, compilation, or execution. Files larger than 1 MB and projects with more than 1,000 Java files are excluded from the scan for responsiveness.

## Implemented checks

| Rule | Signal |
|---|---|
| LONG_METHOD | Method body spans more than 50 source lines. |
| HIGH_COMPLEXITY | Approximate cyclomatic complexity reaches 10 (base score 1 plus counted decisions). |
| DEEP_NESTING | A method contains control-flow nesting deeper than four levels. |
| EMPTY_CATCH | A catch block has no statements. |
| BROAD_CATCH | A catch clause catches `Exception` or `Throwable`. |
| HARDCODED_SECRET | A password/secret/token-like variable is initialized from a non-placeholder string literal. The literal value is never shown. |
| SQL_STRING_CONCAT | A string expression combines SQL statement text with another expression. This is a pattern warning, not taint analysis. |
| COMMAND_EXEC | Source invokes `Runtime.exec` or creates a `ProcessBuilder`. |
| WEAK_DIGEST | Source requests MD5 or SHA-1 through `MessageDigest`. |
| CONSOLE_OUTPUT | Source writes through `System.out` or `System.err`. |

Severity labels are screening priorities, not a vulnerability score or a claim of exploitability. In particular, the security checks use syntax patterns and do not follow data flow, project configuration, or runtime behavior.

## Evaluation materials

`benchmark/` contains small, deliberately constructed Java examples and a rule-level expected-findings file. These are a controlled demonstration corpus, not a representative sample of production software. Use the expected-findings file to compare observed rule IDs against the deliberately planted patterns. This is a controlled demonstration corpus, not a representative sample of production software.

## Planned major-project extensions

AWS hosting, GitHub pull-request integration, team accounts, asynchronous scans, larger analyzer integrations, and history dashboards are intentionally outside this local minor-project build. They are candidate major-project extensions subject to supervisor approval.

## Project structure

- `src/main/java/` - Java application, AST scanning rules, UI, and exporters.
- `benchmark/` - controlled source samples and expected finding labels.
- `build.ps1` / `run-local.bat` - local compilation and launch.



