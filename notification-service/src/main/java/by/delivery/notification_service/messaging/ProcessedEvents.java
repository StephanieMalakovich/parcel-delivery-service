package by.delivery.notification_service.messaging;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

@Component
public class ProcessedEvents {

    private static final int CAPACITY = 10_000;

    private final Set<UUID> ids = Collections.synchronizedSet(Collections.newSetFromMap(
            new LinkedHashMap<UUID, Boolean>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
                    return size() > CAPACITY;
                }
            }));

    public boolean alreadyProcessed(UUID eventId) {
        return ids.contains(eventId);
    }

    public void remember(UUID eventId) {
        ids.add(eventId);
    }
}
