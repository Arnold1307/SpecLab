-- SSO-Konten hängen an der unveränderlichen Kennung des Identity-Providers (issuer + subject), nicht am Benutzernamen.
ALTER TABLE app_users ADD COLUMN sso_issuer varchar(512);
ALTER TABLE app_users ADD COLUMN sso_subject varchar(255);
ALTER TABLE app_users ADD CONSTRAINT ck_app_users_sso CHECK ((sso_issuer IS NULL) = (sso_subject IS NULL));
CREATE UNIQUE INDEX uq_app_users_sso ON app_users (sso_issuer, sso_subject);
