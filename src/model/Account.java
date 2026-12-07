package model;

public record Account(long id, long userId, int number, String name, String type, boolean contra) {
    public boolean debitNormal() {
        boolean normalDebit = type.equals("ASSET") || type.equals("EXPENSE");
        return contra ? !normalDebit : normalDebit;
    }

    @Override
    public String toString() {
        return number + " - " + name + " [" + type + "]";
    }
}
