package dev.sonnymba.vtp.sample.service;

import dev.sonnymba.vtp.annotations.VtpAlias;
import dev.sonnymba.vtp.sample.domain.Client;
import dev.sonnymba.vtp.sample.domain.ClientResume;
import dev.sonnymba.vtp.sample.domain.DTOClientEmailTelephone;
import dev.sonnymba.vtp.sample.domain.DTOClientIdNomPrenomEmail;
import dev.sonnymba.vtp.sample.domain.DTOClientNomPrenomEmailTelephoneVille;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Service written against projections that exist only by their name: no DTO file, no mapper.
 * Every {@code DTOClient...} type below is generated at compile time by the VTP processor.
 */
@VtpAlias(name = "ClientResume", target = "DTOClientNomPrenomVille")
public class ClientService {

    private final ClientRepository repository;

    public ClientService(ClientRepository repository) {
        this.repository = repository;
    }

    /** Read: entity to light DTO with the generated factory. */
    public DTOClientIdNomPrenomEmail lire(long id) {
        return DTOClientIdNomPrenomEmail.of(repository.findById(id));
    }

    /** Read many, through the local alias of DTOClientNomPrenomVille. */
    public List<ClientResume> annuaire() {
        return ClientResume.ofAll(repository.findAll());
    }

    /** Create: DTO to new entity; the id is assigned by the repository. */
    public Client inscrire(DTOClientNomPrenomEmailTelephoneVille inscription) {
        Client client = inscription.toEntity();
        client.setDateCreation(LocalDateTime.now());
        return repository.save(client);
    }

    /** Targeted update: only e-mail and telephone are overwritten. */
    public Client changerContact(long id, DTOClientEmailTelephone contact) {
        Client existing = repository.findById(id).orElseThrow(() -> new NoSuchElementException("Client " + id));
        return repository.save(contact.merge(existing));
    }
}
