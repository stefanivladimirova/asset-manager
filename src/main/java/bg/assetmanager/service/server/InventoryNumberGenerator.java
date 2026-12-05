package bg.assetmanager.service.server;

import org.springframework.stereotype.Component;

import java.time.Year;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Генерира уникален инвентарен номер при регистрация на доставка.
 * Формат: INV-{ГОДИНА}-{SEQUENCE} — напр. INV-2026-0042
 */
@Component
public class InventoryNumberGenerator {

    private final AtomicInteger sequence = new AtomicInteger(0);
    private volatile int lastYear = Year.now().getValue();

    public synchronized String generate() {
        int currentYear = Year.now().getValue();
        if (currentYear != lastYear) {
            sequence.set(0);
            lastYear = currentYear;
        }
        int next = sequence.incrementAndGet();
        return String.format("INV-%d-%04d", currentYear, next);
    }
}
