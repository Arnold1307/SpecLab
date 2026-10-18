-- V13: Die In-Datenbank-Adapter für Tickets, Wiki und Repo heißen nicht mehr "demo".
-- Die Tabellen bleiben unverändert im Inhalt; die Demo-Seeds (db/demo) gibt es nicht mehr.

ALTER TABLE demo_jira_ticket RENAME TO local_ticket;
ALTER TABLE demo_wiki_page RENAME TO local_wiki_page;
ALTER TABLE demo_merge_request RENAME TO local_merge_request;
ALTER SEQUENCE demo_mr_seq RENAME TO local_mr_seq;
ALTER SEQUENCE demo_ticket_seq RENAME TO local_ticket_seq;
