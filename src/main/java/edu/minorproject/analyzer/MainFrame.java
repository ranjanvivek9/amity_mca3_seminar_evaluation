package edu.minorproject.analyzer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.RowFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;
import javax.swing.event.ListSelectionEvent;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MainFrame extends JFrame {
    private static final Color INK = new Color(29, 42, 61);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color ACCENT = new Color(39, 105, 155);
    private static final Color PAGE = new Color(245, 248, 251);
    private final Path appRoot;
    private final JLabel selectedPath = new JLabel("No project folder selected");
    private final JLabel status = new JLabel("Code stays on this computer. Scanning parses source; it does not run it.");
    private final JButton scanButton = new JButton("Scan project");
    private final JComboBox<String> severityFilter = new JComboBox<>(new String[]{"All severities", "High", "Medium", "Low", "Info"});
    private final JComboBox<String> categoryFilter = new JComboBox<>(new String[]{"All categories", "Security pattern", "Maintainability", "Style", "Parsing"});
    private final FindingsModel tableModel = new FindingsModel();
    private final JTable table = new JTable(tableModel);
    private final TableRowSorter<FindingsModel> sorter = new TableRowSorter<>(tableModel);
    private final JTextArea details = new JTextArea();
    private final SummaryPanel summary = new SummaryPanel();
    private final JLabel[] statValues = new JLabel[5];
    private ScanResult latest;
    private Path projectPath;

    public MainFrame(Path appRoot) {
        super("Local Java Project Analyzer");
        this.appRoot = appRoot;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1024, 700));
        setSize(1280, 820);
        setLocationRelativeTo(null);
        setContentPane(buildContent());
        bindEvents();
        updateStats(null);
        details.setText("Select a finding to read its details and recommended next step.\n\nHeuristic warnings need developer review.");
    }

    private JPanel buildContent() {
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(PAGE);
        root.setBorder(BorderFactory.createEmptyBorder(18, 20, 14, 20));
        root.add(buildHeader(), BorderLayout.NORTH);
        JPanel center = new JPanel(new BorderLayout(0, 12));
        center.setOpaque(false);
        center.add(buildStats(), BorderLayout.NORTH);
        center.add(buildWorkspace(), BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);
        status.setForeground(MUTED);
        status.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        root.add(status, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 12));
        header.setOpaque(false);
        JPanel titleBlock = new JPanel(new GridLayout(0, 1, 0, 3));
        titleBlock.setOpaque(false);
        JLabel title = new JLabel("Java Project Quality & Security Analyzer");
        title.setFont(new Font("Segoe UI", Font.BOLD, 23)); title.setForeground(INK);
        JLabel sub = new JLabel("A local, explainable source scanner for small Java projects");
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 13)); sub.setForeground(MUTED);
        titleBlock.add(title); titleBlock.add(sub);
        header.add(titleBlock, BorderLayout.NORTH);

        JPanel actions = new JPanel(new BorderLayout(8, 6));
        actions.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); buttons.setOpaque(false);
        JButton choose = button("Choose folder", false);
        JButton demo = button("Open benchmark", false);
        scanButton.setBackground(ACCENT); scanButton.setForeground(Color.WHITE); scanButton.setFocusPainted(false);
        scanButton.setFont(new Font("Segoe UI", Font.BOLD, 13)); scanButton.setBorder(BorderFactory.createEmptyBorder(9, 18, 9, 18));
        buttons.add(choose); buttons.add(demo); buttons.add(scanButton);
        actions.add(buttons, BorderLayout.WEST);
        selectedPath.setFont(new Font("Segoe UI", Font.PLAIN, 12)); selectedPath.setForeground(MUTED);
        actions.add(selectedPath, BorderLayout.CENTER);
        header.add(actions, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildStats() {
        JPanel row = new JPanel(new GridLayout(1, 5, 10, 0)); row.setOpaque(false);
        String[] labels = {"Java files", "Lines of code", "Methods", "Findings", "Scan time"};
        for (int i = 0; i < labels.length; i++) {
            JPanel card = new JPanel(new GridLayout(0, 1, 0, 5));
            card.setBackground(Color.WHITE); card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(226, 232, 240)), BorderFactory.createEmptyBorder(11, 14, 11, 14)));
            JLabel label = new JLabel(labels[i]); label.setForeground(MUTED); label.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            statValues[i] = new JLabel("—"); statValues[i].setForeground(INK); statValues[i].setFont(new Font("Segoe UI", Font.BOLD, 21));
            card.add(label); card.add(statValues[i]); row.add(card);
        }
        return row;
    }

    private JPanel buildWorkspace() {
        JPanel wrapper = new JPanel(new BorderLayout(10, 10)); wrapper.setOpaque(false);
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); toolbar.setOpaque(false);
        JLabel filters = new JLabel("Filter"); filters.setForeground(MUTED); filters.setFont(new Font("Segoe UI", Font.BOLD, 12));
        severityFilter.setFont(new Font("Segoe UI", Font.PLAIN, 12)); categoryFilter.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        toolbar.add(filters); toolbar.add(severityFilter); toolbar.add(categoryFilter);
        wrapper.add(toolbar, BorderLayout.NORTH);

        table.setRowSorter(sorter); table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(29); table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.setFillsViewportHeight(true); table.setAutoCreateRowSorter(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(90);
        table.getColumnModel().getColumn(1).setPreferredWidth(135);
        table.getColumnModel().getColumn(2).setPreferredWidth(180);
        table.getColumnModel().getColumn(3).setPreferredWidth(250);
        table.getColumnModel().getColumn(4).setPreferredWidth(65);
        JPanel findingsPanel = new JPanel(new BorderLayout(0, 6)); findingsPanel.setBackground(Color.WHITE);
        findingsPanel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(226, 232, 240)), BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        JLabel findingsTitle = new JLabel("Findings"); findingsTitle.setFont(new Font("Segoe UI", Font.BOLD, 14)); findingsTitle.setForeground(INK);
        findingsPanel.add(findingsTitle, BorderLayout.NORTH); findingsPanel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel right = new JPanel(new BorderLayout(8, 8)); right.setOpaque(false); right.setPreferredSize(new Dimension(320, 400));
        JPanel detailPanel = new JPanel(new BorderLayout()); detailPanel.setBackground(Color.WHITE);
        detailPanel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(226, 232, 240)), BorderFactory.createEmptyBorder(11, 12, 11, 12)));
        JLabel detailTitle = new JLabel("Finding details"); detailTitle.setFont(new Font("Segoe UI", Font.BOLD, 14)); detailTitle.setForeground(INK);
        details.setEditable(false); details.setLineWrap(true); details.setWrapStyleWord(true); details.setFont(new Font("Segoe UI", Font.PLAIN, 12)); details.setForeground(INK); details.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        detailPanel.add(detailTitle, BorderLayout.NORTH); detailPanel.add(new JScrollPane(details), BorderLayout.CENTER);
        right.add(detailPanel, BorderLayout.CENTER); right.add(summary, BorderLayout.SOUTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, findingsPanel, right);
        split.setResizeWeight(0.72); split.setBorder(null); split.setDividerSize(8); split.setOpaque(false);
        wrapper.add(split, BorderLayout.CENTER);
        return wrapper;
    }

    private JButton button(String text, boolean primary) {
        JButton b = new JButton(text); b.setFocusPainted(false); b.setFont(new Font("Segoe UI", Font.BOLD, 12));
        b.setBackground(primary ? ACCENT : Color.WHITE); b.setForeground(primary ? Color.WHITE : INK);
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(203, 213, 225)), BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        b.addActionListener(e -> {
            if (text.equals("Choose folder")) chooseFolder();
            else if (text.equals("Open benchmark")) chooseBenchmark();
        });
        return b;
    }

    private void bindEvents() {
        scanButton.addActionListener(e -> scan());
        severityFilter.addActionListener(e -> applyFilters());
        categoryFilter.addActionListener(e -> applyFilters());
        table.getSelectionModel().addListSelectionListener(this::showSelected);
        table.getColumnModel().getColumn(0).setCellRenderer(new SeverityRenderer());
        // Export buttons are attached through a compact context menu on the table.
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem csv = new javax.swing.JMenuItem("Export findings as CSV");
        javax.swing.JMenuItem html = new javax.swing.JMenuItem("Export report as HTML");
        csv.addActionListener(e -> exportCsv()); html.addActionListener(e -> exportHtml());
        menu.add(csv); menu.add(html); table.setComponentPopupMenu(menu);
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent e) { if (e.isPopupTrigger()) menu.show(table, e.getX(), e.getY()); }
            @Override public void mouseReleased(java.awt.event.MouseEvent e) { if (e.isPopupTrigger()) menu.show(table, e.getX(), e.getY()); }
        });
    }

    private void chooseFolder() {
        JFileChooser chooser = new JFileChooser(projectPath == null ? appRoot.toFile() : projectPath.toFile());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); chooser.setDialogTitle("Choose a Java project folder");
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) setProject(chooser.getSelectedFile().toPath());
    }

    private void chooseBenchmark() {
        Path benchmark = appRoot.resolve("benchmark");
        if (!java.nio.file.Files.isDirectory(benchmark)) {
            JOptionPane.showMessageDialog(this, "The bundled benchmark folder was not found. Choose a project folder instead.", "Benchmark unavailable", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        setProject(benchmark);
    }

    private void setProject(Path path) {
        projectPath = path;
        selectedPath.setText(path.toAbsolutePath().toString());
        status.setText("Ready to scan. Source files remain on this computer.");
    }

    private void scan() {
        if (projectPath == null) { chooseFolder(); if (projectPath == null) return; }
        scanButton.setEnabled(false); status.setText("Scanning Java source…");
        new SwingWorker<ScanResult, Void>() {
            @Override protected ScanResult doInBackground() throws Exception { return new AnalyzerEngine().scan(projectPath); }
            @Override protected void done() {
                scanButton.setEnabled(true);
                try {
                    latest = get(); tableModel.setFindings(latest.getFindings()); updateStats(latest); summary.setResult(latest);
                    status.setText("Scan complete. " + latest.getParsedFiles() + " of " + latest.getJavaFiles() + " Java files parsed. Heuristic results require review.");
                    if (!latest.getFindings().isEmpty()) table.setRowSelectionInterval(0, 0);
                    else details.setText("No configured rules matched this scan. That does not prove the project is defect-free.");
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    status.setText("Scan could not be completed.");
                    JOptionPane.showMessageDialog(MainFrame.this, cause.getMessage(), "Scan error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void applyFilters() {
        List<RowFilter<FindingsModel, Integer>> filters = new ArrayList<>();
        String severity = String.valueOf(severityFilter.getSelectedItem()).toUpperCase(Locale.ROOT);
        if (!severity.startsWith("ALL")) filters.add(RowFilter.regexFilter("^" + severity + "$", 0));
        String category = String.valueOf(categoryFilter.getSelectedItem());
        if (!category.startsWith("All")) filters.add(RowFilter.regexFilter("^" + category.toUpperCase(Locale.ROOT) + "$", 1));
        sorter.setRowFilter(filters.isEmpty() ? null : RowFilter.andFilter(filters));
    }

    private void showSelected(ListSelectionEvent event) {
        if (event.getValueIsAdjusting()) return;
        int viewRow = table.getSelectedRow(); if (viewRow < 0) return;
        int row = table.convertRowIndexToModel(viewRow); Finding f = tableModel.findingAt(row);
        details.setText(f.getRuleId() + "  |  " + f.getSeverity() + "\n"
                + f.getCategory().name().replace('_', ' ') + "\n"
                + f.getFile() + ":" + f.getLine() + (f.getElement().isBlank() ? "" : "  |  " + f.getElement())
                + "\n\n" + f.getMessage() + "\n\nRecommended review\n" + f.getRecommendation()
                + "\n\nConfidence: " + f.getConfidence() + "\n\nThese checks are heuristics; validate the code in its project context.");
        details.setCaretPosition(0);
    }

    private void updateStats(ScanResult result) {
        if (result == null) { for (JLabel value : statValues) value.setText("—"); return; }
        statValues[0].setText(result.getParsedFiles() + " / " + result.getJavaFiles());
        statValues[1].setText(String.format(Locale.ROOT, "%,d", result.getLinesOfCode()));
        statValues[2].setText(String.valueOf(result.getMethods()));
        statValues[3].setText(String.valueOf(result.getFindings().size()));
        statValues[4].setText(String.format(Locale.ROOT, "%.2f s", result.getElapsed().toNanos() / 1_000_000_000.0));
    }

    private void exportCsv() {
        if (latest == null) { JOptionPane.showMessageDialog(this, "Run a scan before exporting."); return; }
        JFileChooser chooser = new JFileChooser(); chooser.setSelectedFile(new java.io.File(latest.getProjectName() + "-findings.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try { ReportExporter.writeCsv(latest, chooser.getSelectedFile().toPath()); status.setText("CSV report saved."); }
        catch (IOException ex) { JOptionPane.showMessageDialog(this, ex.getMessage(), "Export error", JOptionPane.ERROR_MESSAGE); }
    }

    private void exportHtml() {
        if (latest == null) { JOptionPane.showMessageDialog(this, "Run a scan before exporting."); return; }
        JFileChooser chooser = new JFileChooser(); chooser.setSelectedFile(new java.io.File(latest.getProjectName() + "-scan-report.html"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try { ReportExporter.writeHtml(latest, chooser.getSelectedFile().toPath()); status.setText("HTML report saved."); }
        catch (IOException ex) { JOptionPane.showMessageDialog(this, ex.getMessage(), "Export error", JOptionPane.ERROR_MESSAGE); }
    }

    private final class FindingsModel extends AbstractTableModel {
        private final String[] columns = {"Severity", "Category", "Rule", "File", "Line"};
        private List<Finding> rows = List.of();
        void setFindings(List<Finding> rows) { this.rows = List.copyOf(rows); fireTableDataChanged(); }
        Finding findingAt(int row) { return rows.get(row); }
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int col) { return columns[col]; }
        @Override public Object getValueAt(int row, int col) {
            Finding f = rows.get(row);
            return switch (col) {
                case 0 -> f.getSeverity().name(); case 1 -> f.getCategory().name().replace('_', ' ');
                case 2 -> f.getRuleId(); case 3 -> f.getFile(); case 4 -> f.getLine(); default -> "";
            };
        }
    }

    private static final class SeverityRenderer extends javax.swing.table.DefaultTableCellRenderer {
        @Override public java.awt.Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                boolean focus, int row, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(t, value, selected, focus, row, column);
            label.setHorizontalAlignment(SwingConstants.CENTER); label.setFont(new Font("Segoe UI", Font.BOLD, 11));
            if (!selected) {
                String v = String.valueOf(value);
                label.setForeground(switch (v) { case "HIGH" -> new Color(177, 54, 48); case "MEDIUM" -> new Color(166, 99, 0); case "LOW" -> new Color(40, 105, 133); default -> MUTED; });
            }
            return label;
        }
    }

    private static final class SummaryPanel extends JPanel {
        private ScanResult result;
        SummaryPanel() { setPreferredSize(new Dimension(300, 150)); setBackground(Color.WHITE); setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(226, 232, 240)), BorderFactory.createEmptyBorder(9, 11, 9, 11))); }
        void setResult(ScanResult result) { this.result = result; repaint(); }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create(); g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(INK); g2.setFont(new Font("Segoe UI", Font.BOLD, 13)); g2.drawString("Severity overview", 12, 20);
            if (result == null) { g2.setColor(MUTED); g2.setFont(new Font("Segoe UI", Font.PLAIN, 12)); g2.drawString("Run a scan to see findings", 12, 48); g2.dispose(); return; }
            Finding.Severity[] levels = {Finding.Severity.HIGH, Finding.Severity.MEDIUM, Finding.Severity.LOW, Finding.Severity.INFO};
            Color[] colors = {new Color(186, 66, 58), new Color(214, 145, 40), new Color(48, 132, 159), new Color(130, 145, 162)};
            long max = Math.max(1, java.util.Arrays.stream(levels).mapToLong(result::count).max().orElse(1));
            int y = 43;
            for (int i=0;i<levels.length;i++) {
                long count = result.count(levels[i]);
                g2.setColor(MUTED); g2.setFont(new Font("Segoe UI", Font.PLAIN, 11)); g2.drawString(levels[i].name(), 12, y+11);
                int width = (int)((getWidth()-82) * (count/(double)max));
                g2.setColor(new Color(239, 243, 247)); g2.fillRoundRect(76,y,Math.max(1,getWidth()-91),13,7,7);
                if (count>0) { g2.setColor(colors[i]); g2.fillRoundRect(76,y,width,13,7,7); }
                g2.setColor(INK); g2.drawString(String.valueOf(count),getWidth()-25,y+11); y+=25;
            }
            g2.dispose();
        }
    }
}
