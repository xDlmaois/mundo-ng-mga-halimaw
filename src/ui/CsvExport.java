package ui;

import model.Entry;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class CsvExport {
    private CsvExport() {
    }

    static void write(Path destination, List<Entry> entries) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(destination, StandardCharsets.UTF_8)) {
            writer.write("Date,Description,Debit Account,Credit Account,Amount");
            writer.newLine();
            for (Entry entry : entries) {
                writer.write(String.join(",",
                        cell(entry.date().toString()),
                        cell(entry.description()),
                        cell(entry.debitLabel()),
                        cell(entry.creditLabel()),
                        cell(java.math.BigDecimal.valueOf(entry.amountCents(), 2).toPlainString())));
                writer.newLine();
            }
        }
    }

    private static String cell(String value) {
        String text = value;
        String leadingText = text.stripLeading();
        if (!leadingText.isEmpty() && "=+-@".indexOf(leadingText.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
