package service;

public record FinancialSummary(long revenues, long expenses, long netIncome,
                               long capital, long drawings, long endingCapital,
                               long totalAssets, long totalLiabilitiesAndEquity) {
    public boolean balanced() {
        return totalAssets == totalLiabilitiesAndEquity;
    }
}
