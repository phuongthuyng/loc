package vn.loc.bank;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.bank.OrderController.Processed;

/** Every order the bank has kept. The file holds one line per change, and the last line of an order counts. */
@Component
class OrderBook {

    private final Map<String, Processed> orders = new ConcurrentHashMap<>();
    private final Path file;
    private final JsonMapper json;

    OrderBook(BankProperties properties, JsonMapper json) throws IOException {
        this.file = properties.dataFile();
        this.json = json;
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file)) {
                Processed processed = json.readValue(line, Processed.class);
                orders.put(processed.order().reference(), processed);
            }
        }
    }

    Processed get(String reference) {
        return orders.get(reference);
    }

    /** Returns the order that was there before, or null. */
    Processed addIfNew(Processed processed) {
        Processed earlier = orders.putIfAbsent(processed.order().reference(), processed);
        if (earlier == null) {
            append(processed);
        }
        return earlier;
    }

    void save(Processed processed) {
        orders.put(processed.order().reference(), processed);
        append(processed);
    }

    List<Processed> paidOn(LocalDate date, ZoneId zone) {
        return orders.values().stream()
                .filter(p -> p.status().equals(OrderController.SUCCEEDED))
                .filter(p -> p.at().atZoneSameInstant(zone).toLocalDate().equals(date))
                .sorted(Comparator.comparing(Processed::at)).toList();
    }

    boolean hasPaid(String receiver, String accountNo, LocalDate from, ZoneId zone) {
        return orders.values().stream().anyMatch(p -> p.status().equals(OrderController.SUCCEEDED)
                && receiver.equals(p.order().toBank()) && accountNo.equals(p.order().toAccountNo())
                && !p.at().atZoneSameInstant(zone).toLocalDate().isBefore(from));
    }

    private synchronized void append(Processed processed) {
        try {
            Files.writeString(file, json.writeValueAsString(processed) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
