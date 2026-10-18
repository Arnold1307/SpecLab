package de.acme.speclab.workshop;

import java.time.Instant;

public record WorkshopExchange(int seq, String sender, String content, String personaId,
        String personaName, Instant createdAt) {}
