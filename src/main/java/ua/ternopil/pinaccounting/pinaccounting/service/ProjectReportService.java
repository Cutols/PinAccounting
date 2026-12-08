package ua.ternopil.pinaccounting.pinaccounting.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.WorkAssignment;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public class ProjectReportService {
    private static final Locale UKRAINIAN = Locale.forLanguageTag("uk-UA");

    public void write(Project project, Map<UUID, Worker> workers, PayrollCalculatorService calculator,
                      Path target) throws IOException {
        Objects.requireNonNull(project, "project");
        Objects.requireNonNull(workers, "workers");
        Objects.requireNonNull(calculator, "calculator");
        Objects.requireNonNull(target, "target");

        Path absolute = target.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent != null) Files.createDirectories(parent);

        FontFiles fontFiles = findUnicodeFonts();
        try (PDDocument document = new PDDocument()) {
            PDType0Font fontRegular = PDType0Font.load(document, fontFiles.regular());
            PDType0Font fontBold = PDType0Font.load(document, fontFiles.bold());
            ReportWriter writer = new ReportWriter(document, fontRegular, fontBold);

            List<Worker> projectWorkers = projectWorkers(project, workers);
            long totalQuantity = totalProjectQuantity(project, calculator);
            BigDecimal totalPay = calculator.calculateTotalProjectPay(project);
            List<Operation> operations = project.getOperations() == null
                    ? List.of()
                    : project.getOperations().stream().filter(Objects::nonNull).toList();

            writer.drawReportHeader(project, projectWorkers.size(), operations.size(), totalPay);
            writer.startSummaryTable();
            int rowNumber = 1;
            for (Worker worker : projectWorkers) {
                writer.drawWorkerSummary(rowNumber++, worker, project, calculator);
            }
            writer.drawSummaryTotal(totalQuantity, totalPay);
            writer.startDetailTable();

            Map<String, List<Operation>> grouped = groupOperations(project, operations);
            for (Map.Entry<String, List<Operation>> category : grouped.entrySet()) {
                writer.drawCategory(category.getKey());
                for (Operation operation : category.getValue()) {
                    writer.drawOperation(operation, category.getKey(), project, projectWorkers, calculator);
                }
            }

            writer.finish();
            document.save(absolute.toFile());
        }
    }

    private static List<Worker> projectWorkers(Project project, Map<UUID, Worker> workers) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (project.getWorkerIds() != null) {
            project.getWorkerIds().stream().filter(Objects::nonNull).forEach(ids::add);
        }
        return ids.stream().map(workers::get).filter(Objects::nonNull).toList();
    }

    private static long totalProjectQuantity(Project project, PayrollCalculatorService calculator) {
        if (project.getOperations() == null) return 0;
        return project.getOperations().stream()
                .filter(Objects::nonNull)
                .mapToLong(operation -> calculator.calculateTotalOperationQty(project, operation.getId()))
                .sum();
    }

    private static Map<String, List<Operation>> groupOperations(Project project, List<Operation> operations) {
        Map<String, List<Operation>> grouped = new LinkedHashMap<>();
        for (Operation operation : operations) {
            String category = operation.getCategoryName() == null || operation.getCategoryName().isBlank()
                    ? "Без категорії" : operation.getCategoryName().trim();
            grouped.computeIfAbsent(category, ignored -> new ArrayList<>()).add(operation);
        }

        Map<String, List<Operation>> ordered = new LinkedHashMap<>();
        if (project.getCategories() != null) {
            for (String value : project.getCategories()) {
                if (value == null) continue;
                String category = value.trim();
                if (grouped.containsKey(category)) ordered.put(category, grouped.get(category));
            }
        }
        grouped.forEach(ordered::putIfAbsent);
        return ordered;
    }

    private static FontFiles findUnicodeFonts() throws IOException {
        String windows = System.getenv("WINDIR");
        List<FontFiles> candidates = new ArrayList<>();
        if (windows != null && !windows.isBlank()) {
            candidates.add(pair(windows + "\\Fonts\\segoeui.ttf", windows + "\\Fonts\\segoeuib.ttf"));
            candidates.add(pair(windows + "\\Fonts\\arial.ttf", windows + "\\Fonts\\arialbd.ttf"));
        }
        candidates.add(pair("C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf"));
        candidates.add(pair("C:\\Windows\\Fonts\\arial.ttf", "C:\\Windows\\Fonts\\arialbd.ttf"));
        candidates.add(pair("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"));
        candidates.add(pair("/usr/share/fonts/truetype/liberation2/LiberationSans-Regular.ttf",
                "/usr/share/fonts/truetype/liberation2/LiberationSans-Bold.ttf"));
        candidates.add(pair("/System/Library/Fonts/Supplemental/Arial.ttf",
                "/System/Library/Fonts/Supplemental/Arial Bold.ttf"));

        return candidates.stream()
                .filter(candidate -> candidate.regular().isFile() && candidate.bold().isFile())
                .findFirst()
                .orElseThrow(() -> new IOException(
                        "Не знайдено пару TrueType-шрифтів із підтримкою української мови."));
    }

    private static FontFiles pair(String regular, String bold) {
        return new FontFiles(new File(regular), new File(bold));
    }

    private static String money(BigDecimal value) {
        return decimal(value) + " ₴";
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "—" : value.strip();
    }

    private static String decimal(BigDecimal value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(UKRAINIAN);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
        format.setRoundingMode(RoundingMode.HALF_UP);
        format.setGroupingUsed(true);
        return format.format(value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP));
    }

    private static String quantity(long value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(UKRAINIAN);
        symbols.setGroupingSeparator(' ');
        DecimalFormat format = new DecimalFormat("#,##0", symbols);
        format.setGroupingUsed(true);
        return format.format(value);
    }

    private record FontFiles(File regular, File bold) {
    }

    private record PdfColor(int red, int green, int blue) {
    }

    @FunctionalInterface
    private interface PageHeader {
        void draw() throws IOException;
    }

    private enum Alignment {
        LEFT,
        CENTER,
        RIGHT
    }

    private static final class ReportWriter {
        private static final PDRectangle PAGE_SIZE = PDRectangle.A4;
        private static final float PAGE_WIDTH = PAGE_SIZE.getWidth();
        private static final float PAGE_HEIGHT = PAGE_SIZE.getHeight();
        private static final float MARGIN = 42;
        private static final float CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN;
        private static final float TOP_MARGIN = 46;
        private static final float BODY_BOTTOM = 55;
        private static final float FOOTER_LINE_Y = 45;
        private static final float FOOTER_TEXT_Y = 27;
        private static final float CELL_PAD_X = 8;
        private static final float CELL_PAD_Y = 6;
        private static final float MIN_ROW_HEIGHT = 27;
        private static final float LINE_GAP = 2;

        private static final PdfColor WHITE = new PdfColor(255, 255, 255);
        private static final PdfColor ZEBRA = new PdfColor(250, 250, 250);
        private static final PdfColor HEADER_GRAY = new PdfColor(243, 244, 246);
        private static final PdfColor CARD_GRAY = new PdfColor(248, 250, 252);
        private static final PdfColor BORDER = new PdfColor(229, 231, 235);
        private static final PdfColor MUTED = new PdfColor(107, 114, 128);
        private static final PdfColor TEXT = new PdfColor(17, 24, 39);
        private static final PdfColor LAVENDER = new PdfColor(237, 233, 254);
        private static final PdfColor KPI_LAVENDER = new PdfColor(243, 232, 255);
        private static final PdfColor KPI_BORDER = new PdfColor(216, 180, 254);
        private static final PdfColor PURPLE = new PdfColor(107, 18, 217);
        private static final PdfColor CATEGORY_TEXT = new PdfColor(76, 29, 149);

        private static final float[] SUMMARY_COLUMNS = {
                30, 145, 120, 90, CONTENT_WIDTH - 385
        };
        private static final float[] DETAIL_COLUMNS = {
                120, 57, 67, 145, 54, CONTENT_WIDTH - 443
        };

        private final PDDocument document;
        private final PDType0Font regular;
        private final PDType0Font bold;
        private PDPage page;
        private PDPageContentStream stream;
        private float y;

        private ReportWriter(PDDocument document, PDType0Font regular, PDType0Font bold) throws IOException {
            this.document = document;
            this.regular = regular;
            this.bold = bold;
            newPage();
        }

        private void drawReportHeader(Project project, int workerCount, int operationCount,
                                      BigDecimal totalPay) throws IOException {
            float top = PAGE_HEIGHT - TOP_MARGIN;
            drawText("Розраховано: Ашуркова Лілія", MARGIN, top - 9, 9, regular, MUTED);

            float titleSize = 16;
            float titleWidth = CONTENT_WIDTH - 182;
            String title = "Звіт по проєкту: " + safe(project.getName());
            List<String> titleLines = wrap(title, bold, titleSize, titleWidth);
            float titleBaseline = top - 31;
            drawLines(titleLines, MARGIN, titleBaseline, titleSize, titleSize + 3, bold, TEXT);

            float metaX = MARGIN + titleWidth + 14;
            float metaWidth = CONTENT_WIDTH - titleWidth - 14;
            String period = "Період: " + safe(project.getCreatedDate());
            String generated = "Дата формування: "
                    + LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(UKRAINIAN));
            drawAlignedLines(wrap(period, regular, 9, metaWidth), metaX, top - 32, metaWidth,
                    9, 11, regular, TEXT, Alignment.RIGHT);
            drawAlignedLines(wrap(generated, regular, 8.5f, metaWidth), metaX, top - 48, metaWidth,
                    8.5f, 10, regular, MUTED, Alignment.RIGHT);

            float titleBottom = titleBaseline - Math.max(0, titleLines.size() - 1) * (titleSize + 3) - 9;
            float cardTop = titleBottom - 13;
            drawKpiCards(cardTop, workerCount, operationCount, totalPay);
            y = cardTop - 62 - 23;
        }

        private void drawKpiCards(float top, int workerCount, int operationCount,
                                  BigDecimal totalPay) throws IOException {
            float gap = 9;
            float cardWidth = (CONTENT_WIDTH - 2 * gap) / 3;
            float height = 62;
            drawKpiCard(MARGIN, top, cardWidth, height, "Співробітників",
                    Integer.toString(workerCount), CARD_GRAY, BORDER, TEXT);
            drawKpiCard(MARGIN + cardWidth + gap, top, cardWidth, height, "Операцій у проєкті",
                    Integer.toString(operationCount), CARD_GRAY, BORDER, TEXT);
            drawKpiCard(MARGIN + 2 * (cardWidth + gap), top, cardWidth, height, "Загальний фонд",
                    money(totalPay), KPI_LAVENDER, KPI_BORDER, PURPLE);
        }

        private void drawKpiCard(float x, float top, float width, float height, String label, String value,
                                 PdfColor background, PdfColor border, PdfColor valueColor) throws IOException {
            drawBox(x, top, width, height, background, border, 0.7f);
            drawText(label, x + 10, top - 19, 9, regular, MUTED);
            drawText(value, x + 10, top - 45, 16, bold, valueColor);
        }

        private void startSummaryTable() throws IOException {
            float headingHeight = 22;
            float headerHeight = summaryHeaderHeight();
            if (y - headingHeight - headerHeight < BODY_BOTTOM) newPage();
            drawSectionTitle("Зведена відомість нарахувань по працівниках");
            drawSummaryHeader();
        }

        private void drawSectionTitle(String title) throws IOException {
            drawText(title, MARGIN, y - 13, 12, bold, TEXT);
            y -= 22;
        }

        private void drawSummaryHeader() throws IOException {
            List<List<String>> lines = List.of(
                    List.of("№"),
                    wrap("Працівник", bold, 9.5f, SUMMARY_COLUMNS[1] - CELL_PAD_X * 2),
                    wrap("Посада", bold, 9.5f, SUMMARY_COLUMNS[2] - CELL_PAD_X * 2),
                    wrap("Виконано,\nшт.", bold, 9.5f, SUMMARY_COLUMNS[3] - CELL_PAD_X * 2),
                    wrap("Нараховано,\n₴", bold, 9.5f, SUMMARY_COLUMNS[4] - CELL_PAD_X * 2)
            );
            float height = rowHeight(lines, 9.5f);
            Alignment[] alignments = {
                    Alignment.CENTER, Alignment.LEFT, Alignment.LEFT, Alignment.RIGHT, Alignment.RIGHT
            };
            drawTableRow(SUMMARY_COLUMNS, lines, height, HEADER_GRAY, bold, 9.5f, alignments);
        }

        private float summaryHeaderHeight() throws IOException {
            List<List<String>> lines = List.of(
                    List.of("№"),
                    wrap("Працівник", bold, 9.5f, SUMMARY_COLUMNS[1] - CELL_PAD_X * 2),
                    wrap("Посада", bold, 9.5f, SUMMARY_COLUMNS[2] - CELL_PAD_X * 2),
                    wrap("Виконано,\nшт.", bold, 9.5f, SUMMARY_COLUMNS[3] - CELL_PAD_X * 2),
                    wrap("Нараховано,\n₴", bold, 9.5f, SUMMARY_COLUMNS[4] - CELL_PAD_X * 2)
            );
            return rowHeight(lines, 9.5f);
        }

        private void drawWorkerSummary(int number, Worker worker, Project project,
                                       PayrollCalculatorService calculator) throws IOException {
            String position = project.getWorkerCategories() == null ? null
                    : project.getWorkerCategories().get(worker.getId().toString());
            if (position == null || position.isBlank()) position = worker.getPosition();
            long workerQuantity = workerQuantity(project, worker.getId());

            List<List<String>> columns = List.of(
                    List.of(Integer.toString(number)),
                    wrap(safe(worker.getFullName()), regular, 9, SUMMARY_COLUMNS[1] - CELL_PAD_X * 2),
                    wrap(safe(position), regular, 9, SUMMARY_COLUMNS[2] - CELL_PAD_X * 2),
                    List.of(quantity(workerQuantity)),
                    List.of(money(calculator.calculateTotalWorkerPay(project, worker.getId())))
            );
            drawFragmentedRow(SUMMARY_COLUMNS, columns,
                    new Alignment[]{Alignment.CENTER, Alignment.LEFT, Alignment.LEFT, Alignment.RIGHT, Alignment.RIGHT},
                    projectRowFont(), 9, number % 2 == 0 ? ZEBRA : WHITE,
                    List.of(this::drawSummaryHeader), false);
        }

        private PDType0Font projectRowFont() {
            return regular;
        }

        private long workerQuantity(Project project, UUID workerId) {
            if (project.getOperations() == null) return 0;
            return project.getOperations().stream()
                    .filter(Objects::nonNull)
                    .map(projectOperation -> project.getAssignment(projectOperation.getId(), workerId))
                    .filter(Objects::nonNull)
                    .mapToLong(WorkAssignment::getQuantity)
                    .sum();
        }

        private void drawSummaryTotal(long totalQuantity, BigDecimal totalPay) throws IOException {
            float height = MIN_ROW_HEIGHT + 4;
            ensureRoom(height, this::drawSummaryHeader);
            drawCell(MARGIN, y, SUMMARY_COLUMNS[0] + SUMMARY_COLUMNS[1] + SUMMARY_COLUMNS[2],
                    height, LAVENDER, BORDER, 0.5f);
            drawCell(MARGIN + SUMMARY_COLUMNS[0] + SUMMARY_COLUMNS[1] + SUMMARY_COLUMNS[2], y,
                    SUMMARY_COLUMNS[3], height, LAVENDER, BORDER, 0.5f);
            drawCell(MARGIN + SUMMARY_COLUMNS[0] + SUMMARY_COLUMNS[1] + SUMMARY_COLUMNS[2] + SUMMARY_COLUMNS[3],
                    y, SUMMARY_COLUMNS[4], height, LAVENDER, BORDER, 0.5f);
            drawText("Разом по проєкту", MARGIN + CELL_PAD_X, baselineInCell(y, height, 10.5f),
                    10.5f, bold, TEXT);
            drawAlignedText(quantity(totalQuantity),
                    MARGIN + SUMMARY_COLUMNS[0] + SUMMARY_COLUMNS[1] + SUMMARY_COLUMNS[2],
                    y, height, SUMMARY_COLUMNS[3], 9, bold, TEXT, Alignment.RIGHT);
            drawAlignedText(money(totalPay),
                    MARGIN + SUMMARY_COLUMNS[0] + SUMMARY_COLUMNS[1] + SUMMARY_COLUMNS[2] + SUMMARY_COLUMNS[3],
                    y, height, SUMMARY_COLUMNS[4], 9, bold, TEXT, Alignment.RIGHT);
            y -= height;
        }

        private void startDetailTable() throws IOException {
            float needed = 22 + detailHeaderHeight() + MIN_ROW_HEIGHT;
            if (y - needed < BODY_BOTTOM) newPage();
            drawSectionTitle("Деталізація виконаних операцій");
            drawDetailHeader();
        }

        private void drawDetailHeader() throws IOException {
            List<List<String>> lines = detailHeaderLines();
            Alignment[] alignments = {
                    Alignment.LEFT, Alignment.RIGHT, Alignment.RIGHT, Alignment.LEFT,
                    Alignment.RIGHT, Alignment.RIGHT
            };
            drawTableRow(DETAIL_COLUMNS, lines, rowHeight(lines, 9), HEADER_GRAY, bold, 9, alignments);
        }

        private float detailHeaderHeight() throws IOException {
            return rowHeight(detailHeaderLines(), 9);
        }

        private List<List<String>> detailHeaderLines() throws IOException {
            return List.of(
                    wrap("Операція", bold, 9, DETAIL_COLUMNS[0] - CELL_PAD_X * 2),
                    wrap("Норма,\nс", bold, 9, DETAIL_COLUMNS[1] - CELL_PAD_X * 2),
                    wrap("Розцінка,\n₴", bold, 9, DETAIL_COLUMNS[2] - CELL_PAD_X * 2),
                    wrap("Виконавці (кількість / сума)", bold, 9, DETAIL_COLUMNS[3] - CELL_PAD_X * 2),
                    wrap("Разом,\nшт.", bold, 9, DETAIL_COLUMNS[4] - CELL_PAD_X * 2),
                    wrap("Сума,\n₴", bold, 9, DETAIL_COLUMNS[5] - CELL_PAD_X * 2)
            );
        }

        private void drawCategory(String category) throws IOException {
            List<String> lines = wrap(category, bold, 9.5f, CONTENT_WIDTH - CELL_PAD_X * 2);
            float height = Math.max(MIN_ROW_HEIGHT, lines.size() * 11.5f + 10);
            ensureRoom(height, this::drawDetailHeader);
            drawCell(MARGIN, y, CONTENT_WIDTH, height, LAVENDER, BORDER, 0.5f);
            drawCellLines(lines, MARGIN + CELL_PAD_X, y, CONTENT_WIDTH - CELL_PAD_X * 2, height,
                    9.5f, 11.5f, bold, CATEGORY_TEXT, Alignment.LEFT, CELL_PAD_Y);
            y -= height;
        }

        private void drawOperation(Operation operation, String category, Project project, List<Worker> workers,
                                   PayrollCalculatorService calculator) throws IOException {
            List<String> operationLines = wrap(safe(operation.getName()), regular, 8.5f,
                    DETAIL_COLUMNS[0] - CELL_PAD_X * 2);
            List<String> performers = new ArrayList<>();
            for (Worker worker : workers) {
                WorkAssignment assignment = project.getAssignment(operation.getId(), worker.getId());
                if (assignment == null || assignment.getQuantity() <= 0) continue;
                BigDecimal rowPay = calculator.calculateRowWorkerPay(project, operation, worker.getId());
                String performer = safe(worker.getFullName()) + " - " + quantity(assignment.getQuantity())
                        + " шт. (" + money(rowPay) + ")";
                performers.addAll(wrap(performer, regular, 8.25f, DETAIL_COLUMNS[3] - CELL_PAD_X * 2));
            }
            if (performers.isEmpty()) performers.add("Не виконано");

            List<String> time = List.of(quantity(operation.getTimeSeconds()));
            List<String> unitPrice = List.of(money(calculator.calculateUnitPrice(operation)));
            long totalQty = calculator.calculateTotalOperationQty(project, operation.getId());
            BigDecimal totalOperationPay = workers.stream()
                    .map(worker -> calculator.calculateRowWorkerPay(project, operation, worker.getId()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            List<String> totalQuantity = List.of(quantity(totalQty));
            List<String> totalAmount = List.of(money(totalOperationPay));

            int maxLines = Math.max(1, Math.max(operationLines.size(), performers.size()));
            float lineHeight = 10.5f;
            int linesPerFragment = maximumFragmentLines(lineHeight);
            for (int start = 0; start < maxLines; start += linesPerFragment) {
                int end = Math.min(maxLines, start + linesPerFragment);
                boolean first = start == 0;
                List<List<String>> fragment = List.of(
                        subLines(operationLines, start, end),
                        first ? time : List.of(),
                        first ? unitPrice : List.of(),
                        subLines(performers, start, end),
                        first ? totalQuantity : List.of(),
                        first ? totalAmount : List.of()
                );
                float height = Math.max(MIN_ROW_HEIGHT, maxLines(fragment) * lineHeight + 2 * CELL_PAD_Y);
                PageHeader repeat = () -> {
                    drawDetailHeader();
                    drawCategory(category);
                };
                ensureRoom(height, repeat);
                drawTableRow(DETAIL_COLUMNS, fragment, height, WHITE, regular, 8.5f,
                        new Alignment[]{Alignment.LEFT, Alignment.RIGHT, Alignment.RIGHT, Alignment.LEFT,
                                Alignment.RIGHT, Alignment.RIGHT});
            }
        }

        private int maximumFragmentLines(float lineHeight) {
            float available = PAGE_HEIGHT - TOP_MARGIN - BODY_BOTTOM - detailHeaderHeightUnchecked()
                    - MIN_ROW_HEIGHT - 2 * CELL_PAD_Y;
            return Math.max(1, (int) Math.floor(available / lineHeight));
        }

        private float detailHeaderHeightUnchecked() {
            try {
                return detailHeaderHeight();
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
        }

        private List<String> subLines(List<String> source, int start, int end) {
            if (start >= source.size()) return List.of();
            return source.subList(start, Math.min(end, source.size()));
        }

        private void drawFragmentedRow(float[] columns, List<List<String>> content, Alignment[] alignments,
                                       PDType0Font font, float fontSize, PdfColor background,
                                       List<PageHeader> pageHeaders, boolean boldText) throws IOException {
            float lineHeight = fontSize + LINE_GAP;
            int lines = maxLines(content);
            int linesPerFragment = Math.max(1, (int) Math.floor(
                    (PAGE_HEIGHT - TOP_MARGIN - BODY_BOTTOM - 2 * CELL_PAD_Y) / lineHeight));
            for (int start = 0; start < lines; start += linesPerFragment) {
                int end = Math.min(lines, start + linesPerFragment);
                List<List<String>> fragment = new ArrayList<>(content.size());
                for (List<String> column : content) {
                    if (start >= column.size()) fragment.add(List.of());
                    else fragment.add(column.subList(start, Math.min(end, column.size())));
                }
                if (start > 0 && fragment.size() > 1) {
                    List<String> continuation = new ArrayList<>(fragment.get(1));
                    if (!continuation.isEmpty()) continuation.set(0, "(продовження) " + continuation.get(0));
                    fragment.set(1, continuation);
                }
                float height = Math.max(MIN_ROW_HEIGHT, maxLines(fragment) * lineHeight + 2 * CELL_PAD_Y);
                PageHeader repeat = pageHeaders.isEmpty() ? null : pageHeaders.getFirst();
                ensureRoom(height, repeat);
                drawTableRow(columns, fragment, height, background, font, fontSize, alignments);
            }
        }

        private int maxLines(List<List<String>> columns) {
            return columns.stream().mapToInt(List::size).max().orElse(1);
        }

        private float rowHeight(List<List<String>> columns, float fontSize) {
            return Math.max(MIN_ROW_HEIGHT, maxLines(columns) * (fontSize + LINE_GAP) + 2 * CELL_PAD_Y);
        }

        private void drawTableRow(float[] columns, List<List<String>> content, float height,
                                  PdfColor background, PDType0Font font, float fontSize,
                                  Alignment[] alignments) throws IOException {
            float x = MARGIN;
            for (int i = 0; i < columns.length; i++) {
                float width = columns[i];
                drawCell(x, y, width, height, background, BORDER, 0.5f);
                List<String> lines = i < content.size() ? content.get(i) : List.of();
                drawCellLines(lines, x + CELL_PAD_X, y, width - 2 * CELL_PAD_X, height,
                        fontSize, fontSize + LINE_GAP, font, TEXT, alignments[i], CELL_PAD_Y);
                x += width;
            }
            y -= height;
        }

        private void drawCellLines(List<String> lines, float x, float top, float width, float height,
                                   float fontSize, float lineHeight, PDType0Font font, PdfColor color,
                                   Alignment alignment, float verticalPadding) throws IOException {
            if (lines == null || lines.isEmpty()) return;
            float contentHeight = lines.size() * lineHeight;
            float firstBaseline = top - Math.max(verticalPadding, (height - contentHeight) / 2)
                    - fontSize * 0.82f;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                float lineWidth = textWidth(line, font, fontSize);
                float lineX = switch (alignment) {
                    case LEFT -> x;
                    case CENTER -> x + (width - lineWidth) / 2;
                    case RIGHT -> x + width - lineWidth;
                };
                drawText(line, lineX, firstBaseline - i * lineHeight, fontSize, font, color);
            }
        }

        private void drawAlignedText(String value, float x, float top, float height, float width,
                                     float fontSize, PDType0Font font, PdfColor color,
                                     Alignment alignment) throws IOException {
            float baseline = baselineInCell(top, height, fontSize);
            float valueWidth = textWidth(value, font, fontSize);
            float textX = switch (alignment) {
                case LEFT -> x + CELL_PAD_X;
                case CENTER -> x + (width - valueWidth) / 2;
                case RIGHT -> x + width - CELL_PAD_X - valueWidth;
            };
            drawText(value, textX, baseline, fontSize, font, color);
        }

        private float baselineInCell(float top, float height, float fontSize) {
            return top - (height - fontSize) / 2 - fontSize * 0.75f;
        }

        private void drawBox(float x, float top, float width, float height, PdfColor fill,
                             PdfColor border, float borderWidth) throws IOException {
            stream.setNonStrokingColor(fill.red() / 255f, fill.green() / 255f, fill.blue() / 255f);
            stream.addRect(x, top - height, width, height);
            stream.fill();
            stream.setStrokingColor(border.red() / 255f, border.green() / 255f, border.blue() / 255f);
            stream.setLineWidth(borderWidth);
            stream.addRect(x, top - height, width, height);
            stream.stroke();
        }

        private void drawCell(float x, float top, float width, float height, PdfColor fill,
                              PdfColor border, float borderWidth) throws IOException {
            drawBox(x, top, width, height, fill, border, borderWidth);
        }

        private void drawLines(List<String> lines, float x, float baseline, float fontSize,
                               float lineHeight, PDType0Font font, PdfColor color) throws IOException {
            for (int i = 0; i < lines.size(); i++) {
                drawText(lines.get(i), x, baseline - i * lineHeight, fontSize, font, color);
            }
        }

        private void drawAlignedLines(List<String> lines, float x, float baseline, float width, float fontSize,
                                      float lineHeight, PDType0Font font, PdfColor color,
                                      Alignment alignment) throws IOException {
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                float textWidth = textWidth(line, font, fontSize);
                float lineX = switch (alignment) {
                    case LEFT -> x;
                    case CENTER -> x + (width - textWidth) / 2;
                    case RIGHT -> x + width - textWidth;
                };
                drawText(line, lineX, baseline - i * lineHeight, fontSize, font, color);
            }
        }

        private void drawText(String value, float x, float baseline, float fontSize,
                              PDType0Font font, PdfColor color) throws IOException {
            stream.beginText();
            stream.setFont(font, fontSize);
            stream.setNonStrokingColor(color.red() / 255f, color.green() / 255f, color.blue() / 255f);
            stream.newLineAtOffset(x, baseline);
            stream.showText(value);
            stream.endText();
        }

        private float textWidth(String text, PDType0Font font, float size) throws IOException {
            return font.getStringWidth(text) / 1000f * size;
        }

        private List<String> wrap(String text, PDType0Font font, float fontSize, float maxWidth)
                throws IOException {
            String normalized = text == null ? "" : text.strip();
            if (normalized.isEmpty()) return List.of("");

            List<String> lines = new ArrayList<>();
            for (String paragraph : normalized.split("\\R", -1)) {
                if (paragraph.isBlank()) {
                    lines.add("");
                    continue;
                }
                StringBuilder current = new StringBuilder();
                for (String word : paragraph.trim().split("\\s+")) {
                    if (textWidth(word, font, fontSize) > maxWidth) {
                        if (!current.isEmpty()) {
                            lines.add(current.toString());
                            current.setLength(0);
                        }
                        splitLongWord(word, font, fontSize, maxWidth, lines);
                        continue;
                    }
                    String candidate = current.isEmpty() ? word : current + " " + word;
                    if (!current.isEmpty() && textWidth(candidate, font, fontSize) > maxWidth) {
                        lines.add(current.toString());
                        current.setLength(0);
                        current.append(word);
                    } else {
                        if (!current.isEmpty()) current.append(' ');
                        current.append(word);
                    }
                }
                if (!current.isEmpty()) lines.add(current.toString());
            }
            return lines.isEmpty() ? List.of("") : lines;
        }

        private void splitLongWord(String word, PDType0Font font, float fontSize, float maxWidth,
                                   List<String> output) throws IOException {
            StringBuilder chunk = new StringBuilder();
            for (int codePoint : word.codePoints().toArray()) {
                String character = new String(Character.toChars(codePoint));
                String candidate = chunk + character;
                if (!chunk.isEmpty() && textWidth(candidate, font, fontSize) > maxWidth) {
                    output.add(chunk.toString());
                    chunk.setLength(0);
                }
                chunk.append(character);
            }
            if (!chunk.isEmpty()) output.add(chunk.toString());
        }

        private void ensureRoom(float height, PageHeader repeatedHeader) throws IOException {
            if (y - height < BODY_BOTTOM) {
                newPage();
                if (repeatedHeader != null) repeatedHeader.draw();
            }
        }

        private void newPage() throws IOException {
            if (stream != null) stream.close();
            page = new PDPage(PAGE_SIZE);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = PAGE_HEIGHT - TOP_MARGIN;
        }

        private void finish() throws IOException {
            if (stream != null) {
                stream.close();
                stream = null;
            }
            int pageCount = document.getNumberOfPages();
            for (int pageNumber = 1; pageNumber <= pageCount; pageNumber++) {
                PDPage footerPage = document.getPage(pageNumber - 1);
                try (PDPageContentStream footer = new PDPageContentStream(
                        document, footerPage, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    footer.setStrokingColor(BORDER.red() / 255f, BORDER.green() / 255f, BORDER.blue() / 255f);
                    footer.setLineWidth(0.5f);
                    footer.moveTo(MARGIN, FOOTER_LINE_Y);
                    footer.lineTo(PAGE_WIDTH - MARGIN, FOOTER_LINE_Y);
                    footer.stroke();
                    drawFooterText(footer, "Program by AshurkovMax • Відомість розрахунку заробітної плати",
                            MARGIN, FOOTER_TEXT_Y, 8.5f, regular, MUTED);
                    String pageLabel = "Сторінка " + pageNumber + " з " + pageCount;
                    float labelWidth = textWidth(pageLabel, regular, 8.5f);
                    drawFooterText(footer, pageLabel, PAGE_WIDTH - MARGIN - labelWidth,
                            FOOTER_TEXT_Y, 8.5f, regular, MUTED);
                }
            }
        }

        private void drawFooterText(PDPageContentStream footer, String value, float x, float baseline,
                                    float fontSize, PDType0Font font, PdfColor color) throws IOException {
            footer.beginText();
            footer.setFont(font, fontSize);
            footer.setNonStrokingColor(color.red() / 255f, color.green() / 255f, color.blue() / 255f);
            footer.newLineAtOffset(x, baseline);
            footer.showText(value);
            footer.endText();
        }

    }
}
