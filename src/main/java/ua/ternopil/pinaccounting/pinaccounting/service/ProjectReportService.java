package ua.ternopil.pinaccounting.pinaccounting.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import ua.ternopil.pinaccounting.pinaccounting.model.Operation;
import ua.ternopil.pinaccounting.pinaccounting.model.Project;
import ua.ternopil.pinaccounting.pinaccounting.model.Worker;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class ProjectReportService {
    public void write(Project project, Map<UUID, Worker> workers, PayrollCalculatorService calculator,
                      Path target) throws IOException {
        Path absolute = target.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent != null) Files.createDirectories(parent);
        File fontFile = findUnicodeFont();
        try (PDDocument document = new PDDocument()) {
            PDType0Font font = PDType0Font.load(document, fontFile);
            ReportWriter writer = new ReportWriter(document, font);
            writer.line("Звіт проєкту", 20, true);
            writer.line(project.getName(), 16, true);
            writer.line("Період: " + project.getCreatedDate(), 11, false);
            writer.line("Співробітників: " + project.getWorkerIds().stream().distinct().count()
                    + "    Операцій: " + project.getOperations().size(), 11, false);
            writer.line("Загальний фонд: " + money(calculator.calculateTotalProjectPay(project)), 12, true);
            writer.space(12);

            for (Operation operation : project.getOperations()) {
                writer.line(operation.getCategoryName() + " — " + operation.getName(), 12, true);
                writer.line("Норма: " + operation.getTimeSeconds() + " с/шт.    Ціна секунди: "
                        + decimal(operation.getRatePerSecond()) + " ₴/с    Розцінка: "
                        + money(calculator.calculateUnitPrice(operation)), 10, false);
                List<String> assigned = new ArrayList<>();
                for (UUID workerId : project.getWorkerIds()) {
                    Worker worker = workers.get(workerId);
                    if (worker == null) continue;
                    var assignment = project.getAssignment(operation.getId(), workerId);
                    if (assignment != null && assignment.getQuantity() > 0) {
                        assigned.add(worker.getFullName() + ": " + assignment.getQuantity() + " шт. / "
                                + money(calculator.calculateRowWorkerPay(project, operation, workerId)));
                    }
                }
                if (assigned.isEmpty()) writer.line("Виконання ще не внесено.", 10, false);
                else for (String item : assigned) writer.wrappedLine("  " + item, 10, false);
                writer.space(7);
            }

            writer.space(8);
            writer.line("Нараховано працівникам", 14, true);
            for (UUID workerId : project.getWorkerIds()) {
                Worker worker = workers.get(workerId);
                if (worker != null) writer.line(worker.getFullName() + " — "
                        + money(calculator.calculateTotalWorkerPay(project, workerId)), 11, false);
            }
            writer.finish();
            document.save(absolute.toFile());
        }
    }

    private static File findUnicodeFont() throws IOException {
        List<String> candidates = new ArrayList<>();
        String windows = System.getenv("WINDIR");
        if (windows != null) {
            candidates.add(windows + "\\Fonts\\arial.ttf");
            candidates.add(windows + "\\Fonts\\segoeui.ttf");
        }
        candidates.add("C:\\Windows\\Fonts\\arial.ttf");
        candidates.add("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf");
        candidates.add("/usr/share/fonts/truetype/liberation2/LiberationSans-Regular.ttf");
        candidates.add("/System/Library/Fonts/Supplemental/Arial.ttf");
        return candidates.stream().map(File::new).filter(File::isFile).findFirst()
                .orElseThrow(() -> new IOException("Не знайдено системний шрифт із підтримкою української мови."));
    }

    private static String money(BigDecimal value) {
        return decimal(value) + " ₴";
    }

    private static String decimal(BigDecimal value) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("uk-UA"));
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
        format.setRoundingMode(RoundingMode.HALF_UP);
        format.setGroupingUsed(true);
        return format.format(value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP));
    }

    private static final class ReportWriter {
        private final PDDocument document;
        private final PDType0Font font;
        private PDPageContentStream stream;
        private float y;
        private final float left = 48;
        private final float width = PDRectangle.A4.getWidth() - 96;

        private ReportWriter(PDDocument document, PDType0Font font) throws IOException {
            this.document = document;
            this.font = font;
            newPage();
        }

        private void line(String text, float size, boolean bold) throws IOException {
            ensureRoom(size + 8);
            text(text, size);
            y -= size + (bold ? 9 : 7);
        }

        private void wrappedLine(String text, float size, boolean bold) throws IOException {
            Collection<String> lines = wrap(text, size);
            for (String value : lines) line(value, size, bold);
        }

        private void space(float points) { y -= points; }

        private void finish() throws IOException {
            if (stream != null) {
                stream.close();
                stream = null;
            }
        }

        private Collection<String> wrap(String text, float size) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String word : text.split("\\s+")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (font.getStringWidth(candidate) / 1000f * size > width && !current.isEmpty()) {
                    lines.add(current.toString());
                    current.setLength(0);
                    current.append(word);
                } else {
                    if (!current.isEmpty()) current.append(' ');
                    current.append(word);
                }
            }
            if (!current.isEmpty()) lines.add(current.toString());
            return lines;
        }

        private void text(String value, float size) throws IOException {
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(left, y);
            stream.showText(value);
            stream.endText();
        }

        private void ensureRoom(float needed) throws IOException {
            if (y - needed < 46) newPage();
        }

        private void newPage() throws IOException {
            if (stream != null) stream.close();
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = page.getMediaBox().getHeight() - 54;
        }
    }
}
