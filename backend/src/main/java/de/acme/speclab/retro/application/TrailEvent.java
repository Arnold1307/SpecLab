package de.acme.speclab.retro.application;

import java.time.Instant;

/** Ein referenzierbares Ereignis in der Spur eines Arbeitspunkts. */
public record TrailEvent(String ref, String kind, Instant at, String personaName, String content, String label) {}
