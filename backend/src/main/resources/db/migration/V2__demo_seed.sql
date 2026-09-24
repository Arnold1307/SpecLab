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
