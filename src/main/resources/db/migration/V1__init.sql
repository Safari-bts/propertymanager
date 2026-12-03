CREATE TABLE app_metadata (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    key_name     VARCHAR(100) NOT NULL UNIQUE,
    value_text   VARCHAR(500),
    created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO app_metadata (key_name, value_text)
VALUES ('app.name', 'PropertyManager'),
       ('app.stage', 'phase-1-skeleton');