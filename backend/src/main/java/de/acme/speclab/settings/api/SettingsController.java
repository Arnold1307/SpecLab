package de.acme.speclab.settings.api;

import de.acme.speclab.settings.application.AiConnectionSettings;
import de.acme.speclab.settings.application.JiraConnectionSettings;
import de.acme.speclab.settings.application.SettingsService;
import de.acme.speclab.settings.application.SettingsService.SettingView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** Admin-only (path rule /api/admin/**). Only the known connection settings can be written. */
@RestController
@RequestMapping("/api/admin/settings")
public class SettingsController {

    public record SettingBody(String value) {}

    /** key -> whether the value is a secret */
    static final Map<String, Boolean> KNOWN = Map.of(
        "ai.base-url", false,
        "ai.api-key", true,
        "ai.model", false,
        "jira.base-url", false,
        "jira.email", false,
        "jira.api-token", true,
        "jira.project-key", false);

    private final SettingsService settings;
    private final AiConnectionSettings ai;
    private final JiraConnectionSettings jira;

    public SettingsController(SettingsService settings, AiConnectionSettings ai, JiraConnectionSettings jira) {
        this.settings = settings;
        this.ai = ai;
        this.jira = jira;
    }

    @GetMapping
    public List<SettingView> all() {
        return KNOWN.keySet().stream().sorted().map(settings::view).toList();
    }

    @PutMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void put(@PathVariable String key, @RequestBody SettingBody body) {
        Boolean secret = KNOWN.get(key);
        if (secret == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unbekannte Einstellung: " + key);
        }
        if (key.startsWith("ai.")) {
            try {
                ai.applyWith(key, body.value());
            } catch (IllegalStateException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
            }
        }
        if (key.startsWith("jira.")) {
            try {
                jira.applyWith(key, body.value());
            } catch (IllegalStateException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
            }
        }
        settings.put(key, body.value(), secret);
    }
}
