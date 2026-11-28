-- Test-only seed for the monolith, runs after database-setup.sql.
-- Accounts match the defaults used by the microservices stack (ADMIN_EMAIL / ADMIN_PASSWORD).
--   admin@dutydesk.com / Admin1-   (ADMIN)
--   guest@dutydesk.com / Guest1-   (GUEST, used to check masked responses)

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX IF NOT EXISTS templates_name_fuzzy_search_index ON templates USING GIN (name gin_trgm_ops);

INSERT INTO participants (id, email, full_name, password, version, role_id)
VALUES ('00000000-0000-4000-8000-000000000001', 'admin@dutydesk.com', 'System Administrator',
        '$2y$10$8JBtP7mO960IXwUBjJWFhOs56uTpXuN/u7iAQjtu.mHU6t3L.C5jW', 0,
        '5bd48aa6-2829-40da-93df-88563633578c');

INSERT INTO participants (id, email, full_name, password, version, role_id)
VALUES ('00000000-0000-4000-8000-000000000002', 'guest@dutydesk.com', 'Guest Viewer',
        '$2y$10$ioQXqzqLi5I2eg0NM63aXO94Mapewtd9J/JeVkBnTcW6y4EuDeh8i', 0,
        'bd2dc76e-9117-42c3-882f-d440f51a7641');
