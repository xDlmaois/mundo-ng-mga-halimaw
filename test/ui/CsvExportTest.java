package ui;

import model.Entry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvExportTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void quotesCsvFieldsAndNeutralizesFormulaLikeDescriptions() throws Exception {
        Path destination = temporaryDirectory.resolve("transactions.csv");
        Entry entry = new Entry(1, 1, LocalDate.of(2026, 12, 6),
                "=1+1, \"memo\"", 1, 101, "Cash",
                2, 301, "Owner's Capital", 1234, false);

        CsvExport.write(destination, List.of(entry));

        assertEquals(List.of(
                "Date,Description,Debit Account,Credit Account,Amount",
                "\"2026-12-06\",\"'=1+1, \"\"memo\"\"\",\"101 - Cash\",\"301 - Owner's Capital\",\"12.34\""),
                Files.readAllLines(destination));
    }
}
