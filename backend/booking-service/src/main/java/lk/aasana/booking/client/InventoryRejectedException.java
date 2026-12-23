package lk.aasana.booking.client;

public class InventoryRejectedException extends RuntimeException {
    private final int status;

    public InventoryRejectedException(int status) {
        super("Inventory rejected the operation with HTTP " + status);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
