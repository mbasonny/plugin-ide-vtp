package dev.sonnymba.vtp.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class SecurityPolicyTest {

    private final SecurityPolicy policy = SecurityPolicy.defaults();

    @ParameterizedTest
    @ValueSource(strings = {"password", "motDePasse", "mot_de_passe", "apiKey", "resetTokenExpiry", "clientSecret", "codePin", "privateKey"})
    void blacklistsSensitiveWords(String property) {
        assertThat(policy.isBlacklisted(property)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"nom", "shipping", "spinner", "passager", "tokenizer", "description", "prixAchat"})
    void doesNotBlacklistInnocentNames(String property) {
        assertThat(policy.isBlacklisted(property)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "createdAt", "dateCreation", "date_creation", "version", "createdBy"})
    void protectsIdentifiersAndCreationMetadata(String property) {
        assertThat(policy.isProtected(property)).isTrue();
    }

    @Test
    void optionsExtendTheDefaults() {
        SecurityPolicy custom = new SecurityPolicy(SecurityPolicy.csv("numeroCarte, iban"), SecurityPolicy.csv("reference"));

        assertThat(custom.isBlacklisted("numeroCarte")).isTrue();
        assertThat(custom.isBlacklisted("iban")).isTrue();
        assertThat(custom.isProtected("reference")).isTrue();
        assertThat(custom.isBlacklisted("password")).isTrue();
        assertThat(SecurityPolicy.csv(" ")).isEqualTo(Set.of());
    }

    @Test
    void similaritySuggestsClosestName() {
        assertThat(Similarity.closest("prixAchatt", Set.of("prixAchat", "prixVente", "nom"))).contains("prixAchat");
        assertThat(Similarity.closest("zzzzzz", Set.of("nom"))).isEmpty();
        assertThat(Similarity.distance("kitten", "sitting")).isEqualTo(3);
    }
}
