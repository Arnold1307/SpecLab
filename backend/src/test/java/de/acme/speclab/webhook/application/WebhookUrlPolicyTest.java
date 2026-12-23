package de.acme.speclab.webhook.application;

import de.acme.speclab.shared.DomainRuleViolation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookUrlPolicyTest {

    private final WebhookUrlPolicy strict = new WebhookUrlPolicy(false, false);

    @Test void acceptsHttpsToPublicAddress() {
        assertThatCode(() -> strict.validate("https://93.184.216.34/hook")).doesNotThrowAnyException();
    }

    @Test void rejectsPlainHttpByDefault() {
        assertThatThrownBy(() -> strict.validate("http://93.184.216.34/hook"))
                .isInstanceOf(DomainRuleViolation.class).hasMessageContaining("https");
    }

    @Test void rejectsInternalAddresses() {
        for (String url : new String[] {
                "https://127.0.0.1/x", "https://10.1.2.3/x", "https://192.168.0.5/x",
                "https://169.254.169.254/latest/meta-data", "https://0.0.0.0/x",
                "https://[::1]/x", "https://[fd00::1]/x"}) {
            assertThatThrownBy(() -> strict.validate(url))
                    .as(url)
                    .isInstanceOf(DomainRuleViolation.class).hasMessageContaining("interne Adresse");
        }
    }

    @Test void rejectsUserInfoBlankAndMalformed() {
        assertThatThrownBy(() -> strict.validate("https://user:secret@93.184.216.34/x"))
                .isInstanceOf(DomainRuleViolation.class).hasMessageContaining("Zugangsdaten");
        assertThatThrownBy(() -> strict.validate("  "))
                .isInstanceOf(DomainRuleViolation.class).hasMessageContaining("fehlt");
        assertThatThrownBy(() -> strict.validate("not a url"))
                .isInstanceOf(DomainRuleViolation.class).hasMessageContaining("ungültig");
    }

    @Test void unresolvableHostIsARetryableError() {
        assertThatThrownBy(() -> strict.validate("https://no-such-host.invalid/hook"))
                .isInstanceOf(WebhookUrlPolicy.UnresolvableTargetException.class);
    }

    @Test void localTestSettingsAllowHttpAndPrivateTargets() {
        WebhookUrlPolicy local = new WebhookUrlPolicy(true, true);
        assertThatCode(() -> local.validate("http://127.0.0.1:9000/hook")).doesNotThrowAnyException();
    }
}
