package de.acme.speclab.shared.events;

import java.util.UUID;

// Empfangsbestätigung "accepted" der Übergabe einer freigegebenen Spec (ACTOR / Prüfstand).
// Schnittstelle: Ein Eingang (Import-Quittung) publiziert dieses Ereignis; bis dahin nur Test-Hook.
// Setzt in feature.SpecLifecycleListener die Stufe APPROVED -> IMPLEMENTATION (Q-3).
public record SpecHandoffAccepted(UUID workItemId, UUID specVersionId, String specRef) {}
