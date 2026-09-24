INSERT INTO persona(id, name, role, avatar_color) VALUES
 ('lena','Lena','RE','#4f46e5'),
 ('tom','Tom','DEV','#0891b2'),
 ('sara','Sara','QA','#db2777'),
 ('paul','Paul','PO','#ca8a04');

INSERT INTO demo_jira_ticket(key, title, type, priority, status, description, linked, module_hint) VALUES
 ('PROJ-347','Payment-Retry bei fehlgeschlagenen Transaktionen','Story','HIGH','To Do',
  'Fehlgeschlagene Zahlungen (Timeouts, Soft Declines) sollen automatisch erneut versucht werden, damit weniger Bestellungen verloren gehen. Anbieter: Stripe, PayPal, SEPA.', false, 'Zahlung'),
 ('PROJ-380','Mehrsprachige Vertragsdokumente','Story','MEDIUM','To Do',
  'Vertragsdokumente sollen auf Deutsch, Englisch und Französisch erzeugt werden können.', false, 'Vertrag'),
 ('PROJ-381','Erinnerung per SMS vor Fälligkeit','Story','MEDIUM','To Do',
  'Kundinnen und Kunden erhalten drei Tage vor Fälligkeit einer Prämie eine SMS-Erinnerung.', false, 'Benachrichtigung'),
 ('PROJ-384','Dashboard für Schadensmeldungen','Epic','HIGH','To Do',
  'Sachbearbeitung braucht eine Übersicht offener Schadensmeldungen mit Status und Frist.', false, 'Schaden'),
 ('PROJ-371','Kundensuche nach Vertragsnummer','Story','LOW','To Do',
  'Im Kundenportal soll nach Vertragsnummer gesucht werden können.', false, 'Kunde'),
 ('PROJ-374','Rate-Limit für die öffentliche API','Task','MEDIUM','To Do',
  'Die öffentliche API soll je Client begrenzt werden, um Missbrauch zu verhindern.', false, 'Gateway');

INSERT INTO demo_wiki_page(path, branch, title, content_md, commit_hash, updated_at) VALUES
 ('openwiki/payment.md','dev','Zahlungsmodul (payment/)',
  E'# Zahlungsmodul\n\nDas Modul `payment/` bindet die Zahlungsanbieter Stripe und PayPal an; SEPA-Lastschriften werden nur gelesen.\n\n## Circuit Breaker\nAlle Aufrufe an Zahlungsanbieter laufen über einen Circuit Breaker (Resilience4j). Nach 5 Fehlern in 30 Sekunden öffnet er für 60 Sekunden.\n\n## RetryHandler\nEin einfacher `RetryHandler` existiert, wiederholt aber nur Netzwerk-Timeouts einmal und loggt dabei die vollständige Kartennummer.\n\n## Idempotenz\nBestellungen haben eine `orderId`; ein Idempotency-Key wird bisher nicht an die Anbieter übergeben.',
  'a3f9c2', now() - interval '2 hours'),
 ('openwiki/payment.md','main','Zahlungsmodul (payment/)',
  E'# Zahlungsmodul\n\nDas Modul `payment/` bindet Stripe und PayPal an. Aufrufe laufen über einen Circuit Breaker.',
  '91be07', now() - interval '3 days'),
 ('openwiki/checkout.md','dev','Checkout (checkout/)',
  E'# Checkout\n\nDer Checkout erzeugt eine Bestellung, reserviert den Warenkorb und startet die Zahlung über `payment/`. Rabattcodes werden hier geprüft.',
  'a3f9c2', now() - interval '2 hours'),
 ('openwiki/auth.md','dev','Anmeldung (auth/)',
  E'# Anmeldung\n\nOAuth2 mit Keycloak. Sitzungen laufen nach 30 Minuten Inaktivität ab. Passkeys sind in Arbeit (PROJ-368).',
  'a3f9c2', now() - interval '1 day'),
 ('openwiki/notification.md','dev','Benachrichtigungen (notification/)',
  E'# Benachrichtigungen\n\nE-Mail-Versand über den Mail-Service. SMS gibt es noch nicht.',
  '77d0e1', now() - interval '5 days'),
 ('openwiki/contract.md','dev','Verträge (contract/)',
  E'# Verträge\n\nVertragsdokumente werden als PDF auf Deutsch erzeugt (Template-Engine: Thymeleaf).',
  '77d0e1', now() - interval '5 days');

-- 22 Karten (PROJ-347 entsteht live in der Demo und macht 23)
INSERT INTO work_item(id, key, type, category, priority, title, description, change_name, stage, stage_hint, ticket_status, origin, created_by, created_at, updated_at) VALUES
 (gen_random_uuid(),'PROJ-362','FEATURE','FEATURE','MEDIUM','PDF-Export für Rechnungen','Rechnungen als PDF herunterladen.','pdf-export-rechnungen','DRAFT','Prüfen 2/6','To Do','JIRA','lena', now()-interval '3 days', now()-interval '2 hours'),
 (gen_random_uuid(),'PROJ-376','INCIDENT','BUGFIX','HIGH','Falscher Betrag bei Teilstorno','Nach Teilstorno wird der Rabatt nicht erhalten.','falscher-betrag-teilstorno','DRAFT','Spec-Entwurf v1','To Do','ACCEPTANCE','sara', now()-interval '1 day', now()-interval '5 hours'),
 (gen_random_uuid(),'PROJ-363','FEATURE','FEATURE','LOW','Adressvalidierung im Kundenportal','Adressen beim Speichern prüfen.','adressvalidierung-kundenportal','DRAFT','Werkstatt starten','To Do','JIRA','lena', now()-interval '6 hours', now()-interval '6 hours'),
 (gen_random_uuid(),'PROJ-365','FEATURE','FEATURE','MEDIUM','Benachrichtigung bei Vertragsablauf','Kundinnen und Kunden 30 Tage vor Vertragsende informieren.','benachrichtigung-vertragsablauf','APPROVAL','Wartet auf Freigabe','To Do','JIRA','lena', now()-interval '4 days', now()-interval '1 day'),
 (gen_random_uuid(),'PROJ-370','INCIDENT','SECURITY','HIGH','Session-Timeout verkürzen','Sitzungen laufen zu spät ab (Audit-Befund).','session-timeout-verkuerzen','APPROVAL','Wartet auf Freigabe','To Do','MANUAL','lena', now()-interval '2 days', now()-interval '20 hours'),
 (gen_random_uuid(),'PROJ-368','FEATURE','FEATURE','HIGH','Login mit Passkey','Anmeldung ohne Passwort per Passkey.','login-mit-passkey','IMPLEMENTATION','Task 4/9','In Progress','JIRA','lena', now()-interval '9 days', now()-interval '3 hours'),
 (gen_random_uuid(),'PROJ-358','FEATURE','REFACTOR','MEDIUM','Adressmodul entkoppeln','Adresslogik in eigenes Modul.','adressmodul-entkoppeln','IMPLEMENTATION','Task 2/5','In Progress','JIRA','tom', now()-interval '7 days', now()-interval '1 day'),
 (gen_random_uuid(),'PROJ-359','INCIDENT','BUGFIX','MEDIUM','Doppelte E-Mail bei Registrierung','Bestätigungsmail kommt zweimal.','doppelte-e-mail','IMPLEMENTATION','Task 1/3','In Progress','MANUAL','sara', now()-interval '5 days', now()-interval '1 day'),
 (gen_random_uuid(),'PROJ-369','FEATURE','FEATURE','MEDIUM','Barrierefreie PDF-Rechnungen','PDF/UA-konforme Rechnungen.','barrierefreie-pdf-rechnungen','IMPLEMENTATION','Coding-Agent startet','In Progress','JIRA','lena', now()-interval '3 days', now()-interval '4 hours'),
 (gen_random_uuid(),'PROJ-356','FEATURE','FEATURE','MEDIUM','CSV-Import für Verträge','Verträge per CSV importieren.','csv-import-vertraege','DEV_TEST','8/8 ✓','In Review','JIRA','lena', now()-interval '12 days', now()-interval '1 day'),
 (gen_random_uuid(),'PROJ-357','INCIDENT','BUGFIX','HIGH','Rundungsfehler bei Beiträgen','Cent-Beträge werden falsch gerundet.','rundungsfehler-beitraege','DEV_TEST','3/4 ⚠','In Review','MANUAL','sara', now()-interval '6 days', now()-interval '8 hours'),
 (gen_random_uuid(),'PROJ-360','FEATURE','REFACTOR','LOW','OpenTelemetry einführen','Tracing für alle Services.','opentelemetry-einfuehren','DEV_TEST','5/5 ✓','In Review','JIRA','tom', now()-interval '10 days', now()-interval '2 days'),
 (gen_random_uuid(),'PROJ-338','FEATURE','FEATURE','HIGH','Rabattcodes im Checkout','Gutscheincodes im Checkout einlösen.','rabattcodes-checkout','STAGING','Abnahme durch RE','In Review','JIRA','lena', now()-interval '20 days', now()-interval '4 hours'),
 (gen_random_uuid(),'PROJ-340','FEATURE','FEATURE','LOW','Dark Mode für das Dashboard','Dunkles Farbschema.','dark-mode-dashboard','STAGING','3/3 ✓','In Review','JIRA','lena', now()-interval '18 days', now()-interval '4 hours'),
 (gen_random_uuid(),'PROJ-352','INCIDENT','BUGFIX','HIGH','Login-Timeout beim OAuth-Redirect','Redirect bricht nach 10 s ab.','login-timeout-oauth','STAGING','2/2 ✓','In Review','MANUAL','sara', now()-interval '8 days', now()-interval '4 hours'),
 (gen_random_uuid(),'PROJ-355','INCIDENT','SECURITY','HIGH','CVE-2026-4891 Dependency-Update','jackson-databind aktualisieren.','cve-2026-4891','STAGING','1/1 ✓','In Review','MONITORING','tom', now()-interval '5 days', now()-interval '4 hours'),
 (gen_random_uuid(),'PROJ-348','FEATURE','REFACTOR','MEDIUM','Auth-Modul auf neues Token-Format','Neues JWT-Format.','auth-token-format','STAGING','4/4 ✓','In Review','JIRA','tom', now()-interval '15 days', now()-interval '4 hours'),
 (gen_random_uuid(),'PROJ-361','FEATURE','FEATURE','MEDIUM','Webhook-Retry-Queue','Fehlgeschlagene Webhooks erneut senden.','webhook-retry-queue','STAGING','2/3','In Review','JIRA','lena', now()-interval '11 days', now()-interval '4 hours'),
 (gen_random_uuid(),'PROJ-330','FEATURE','FEATURE','HIGH','Online-Kündigung','Kündigungsbutton nach § 312k BGB.','online-kuendigung','PRODUCTION','live · v4.2.1','Done','JIRA','lena', now()-interval '30 days', now()-interval '2 days'),
 (gen_random_uuid(),'PROJ-331','INCIDENT','SECURITY','HIGH','TLS 1.3 erzwingen','Alte TLS-Versionen abschalten.','tls-1-3','PRODUCTION','live · v4.2.1','Done','MONITORING','tom', now()-interval '25 days', now()-interval '2 days'),
 (gen_random_uuid(),'PROJ-327','INCIDENT','BUGFIX','MEDIUM','Zeitzonen in Terminen','Termine um eine Stunde verschoben.','zeitzonen-termine','PRODUCTION','live · v4.2.1','Done','MANUAL','sara', now()-interval '28 days', now()-interval '2 days'),
 (gen_random_uuid(),'PROJ-329','FEATURE','FEATURE','MEDIUM','Passwort-Reset per Mail','Selbstständig Passwort zurücksetzen.','passwort-reset-mail','PRODUCTION','live · v4.2.1','Done','JIRA','lena', now()-interval '35 days', now()-interval '9 days');

-- Stage-Historie: Anlage + Wechsel in die aktuelle Spalte
INSERT INTO stage_transition(id, work_item_id, persona_id, from_stage, to_stage, reason, at)
SELECT gen_random_uuid(), id, created_by, NULL, 'DRAFT', 'Angelegt', created_at FROM work_item;
INSERT INTO stage_transition(id, work_item_id, persona_id, from_stage, to_stage, reason, at)
SELECT gen_random_uuid(), id, NULL, 'DRAFT', stage, 'Stand aus JIRA übernommen', updated_at FROM work_item WHERE stage <> 'DRAFT';

-- Eingereichte Spec für PROJ-365 (zur Freigabe)
WITH w AS (SELECT id FROM work_item WHERE key = 'PROJ-365'),
     v AS (INSERT INTO spec_version(id, work_item_id, version_no, status, why, what, design_md, merge_request_ref, created_at)
           SELECT gen_random_uuid(), w.id, 1, 'IN_REVIEW',
                  'Kundinnen und Kunden verpassen das Vertragsende und fallen in teurere Anschlusstarife.',
                  'SpecLab informiert 30 Tage vor Vertragsende per E-Mail und im Kundenportal.',
                  E'- Täglicher Job im Modul `contract/`\n- Versand über den bestehenden Mail-Service',
                  '!479', now() - interval '1 day' FROM w RETURNING id),
     r AS (INSERT INTO requirement(id, spec_version_id, capability, title, text, seq)
           SELECT gen_random_uuid(), v.id, 'contract', 'Erinnerung vor Vertragsende',
                  'Das System SHALL 30 Tage vor Vertragsende eine E-Mail senden.', 1 FROM v RETURNING id, spec_version_id)
INSERT INTO scenario(id, requirement_id, title, given_text, when_text, then_text, origin, decision_topics, seq)
SELECT gen_random_uuid(), r.id, 'Erinnerung wird verschickt', 'ein Vertrag endet in 30 Tagen',
       'der tägliche Job läuft', 'erhält die Kundin eine E-Mail mit dem Enddatum', 'GENERATED', '["Zeitpunkt"]', 1 FROM r;

INSERT INTO spec_task(id, spec_version_id, seq, text)
SELECT gen_random_uuid(), id, 1, 'Täglichen Job anlegen' FROM spec_version WHERE merge_request_ref = '!479';

