-- Settings menu: connection values edited in the app. Secrets are AES-GCM encrypted (SecretCipher).
CREATE TABLE app_settings (
  key        varchar(64) PRIMARY KEY,
  value      text        NOT NULL,
  secret     boolean     NOT NULL DEFAULT false,
  updated_at timestamptz NOT NULL DEFAULT now()
);
