package model;

import java.time.LocalDate;

public record Entry(long id, long userId, LocalDate date, String description,
                    long debitAccountId, int debitNumber, String debitName,
                    long creditAccountId, int creditNumber, String creditName,
                    long amountCents, boolean adjustment) {
    public String debitLabel() {
        return debitNumber + " - " + debitName;
    }

    public String creditLabel() {
        return creditNumber + " - " + creditName;
    }
}
