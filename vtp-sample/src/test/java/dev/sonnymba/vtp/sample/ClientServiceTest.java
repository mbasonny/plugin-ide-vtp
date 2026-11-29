package dev.sonnymba.vtp.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.sonnymba.vtp.sample.domain.Client;
import dev.sonnymba.vtp.sample.domain.ClientResume;
import dev.sonnymba.vtp.sample.domain.DTOClientEmailTelephone;
import dev.sonnymba.vtp.sample.domain.DTOClientIdNomPrenomEmail;
import dev.sonnymba.vtp.sample.domain.DTOClientNomPrenomEmailTelephoneVille;
import dev.sonnymba.vtp.sample.service.ClientRepository;
import dev.sonnymba.vtp.sample.service.ClientService;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClientServiceTest {

    private ClientRepository repository;
    private ClientService service;

    @BeforeEach
    void setUp() {
        repository = new ClientRepository();
        service = new ClientService(repository);
        repository.save(new Client(null, "Ngono", "Aïcha", "aicha.ngono@example.cm", "+237 600 000 101", "Douala"));
        repository.save(new Client(null, "Tremblay", "Luc", "luc.tremblay@example.ca", "+1 514 555 0102", "Montréal"));
    }

    @Test
    @DisplayName("of() extracts exactly the fields named by the type")
    void readProjection() {
        DTOClientIdNomPrenomEmail dto = service.lire(1L);

        assertThat(dto).isEqualTo(new DTOClientIdNomPrenomEmail(1L, "Ngono", "Aïcha", "aicha.ngono@example.cm"));
        assertThat(DTOClientIdNomPrenomEmail.class.isRecord()).isTrue();
        assertThat(DTOClientIdNomPrenomEmail.class.getRecordComponents()).extracting("name")
                .containsExactly("id", "nom", "prenom", "email");
    }

    @Test
    void readMissingGivesNull() {
        assertThat(service.lire(99L)).isNull();
    }

    @Test
    @DisplayName("an alias is a readable name for the projection")
    void aliasProjection() {
        assertThat(service.annuaire()).containsExactly(
                new ClientResume("Ngono", "Aïcha", "Douala"),
                new ClientResume("Tremblay", "Luc", "Montréal"));
    }

    @Test
    @DisplayName("toEntity() builds a new entity without id")
    void createFromProjection() {
        var inscription = new DTOClientNomPrenomEmailTelephoneVille("Fotso", "Brice", "brice.fotso@example.cm", "+237 600 000 103", "Yaoundé");

        Client created = service.inscrire(inscription);

        assertThat(created.getId()).isEqualTo(3L);
        assertThat(created.getVille()).isEqualTo("Yaoundé");
        assertThat(created.isActif()).isTrue();
    }

    @Test
    @DisplayName("merge() only touches the projected fields and skips nulls")
    void mergeProjection() {
        Client before = repository.findById(2L).orElseThrow();
        LocalDateTime createdAt = before.getDateCreation();

        Client updated = service.changerContact(2L, new DTOClientEmailTelephone("luc.t@example.ca", null));

        assertThat(updated.getEmail()).isEqualTo("luc.t@example.ca");
        assertThat(updated.getTelephone()).isEqualTo("+1 514 555 0102");
        assertThat(updated.getNom()).isEqualTo("Tremblay");
        assertThat(updated.getDateCreation()).isEqualTo(createdAt);
    }

    @Test
    void mergeUnknownClientFails() {
        assertThatThrownBy(() -> service.changerContact(42L, new DTOClientEmailTelephone("x@example.cm", null)))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    @DisplayName("protected id is exposed for reading but never merged")
    void idIsNotMerged() {
        Client target = repository.findById(1L).orElseThrow();

        new DTOClientIdNomPrenomEmail(777L, null, "Aïcha-Marie", null).merge(target);

        assertThat(target.getId()).isEqualTo(1L);
        assertThat(target.getPrenom()).isEqualTo("Aïcha-Marie");
        assertThat(target.getNom()).isEqualTo("Ngono");
    }

    @Test
    @DisplayName("records give value semantics for free")
    void valueSemantics() {
        var a = new DTOClientEmailTelephone("a@example.cm", "1");
        var b = new DTOClientEmailTelephone("a@example.cm", "1");
        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
        assertThat(a.toString()).isEqualTo("DTOClientEmailTelephone[email=a@example.cm, telephone=1]");
    }
}
