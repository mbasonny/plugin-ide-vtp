package dev.sonnymba.vtp.sample.service;

import dev.sonnymba.vtp.sample.domain.Client;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Minimal in-memory repository, so that the sample stays framework-free. */
public class ClientRepository {

    private final Map<Long, Client> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public Client save(Client client) {
        if (client.getId() == null) {
            client.setId(sequence.incrementAndGet());
        }
        store.put(client.getId(), client);
        return client;
    }

    public Optional<Client> findById(long id) {
        return Optional.ofNullable(store.get(id));
    }

    public List<Client> findAll() {
        List<Client> all = new ArrayList<>(store.values());
        all.sort((a, b) -> Long.compare(a.getId(), b.getId()));
        return all;
    }
}
