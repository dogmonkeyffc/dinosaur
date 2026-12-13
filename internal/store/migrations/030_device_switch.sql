CREATE TABLE device_switches (
 device_hash TEXT PRIMARY KEY REFERENCES sessions(token_hash) ON DELETE CASCADE,
 seen INTEGER NOT NULL,
 target INTEGER REFERENCES users(id) ON DELETE SET NULL,
 requested_by TEXT REFERENCES sessions(token_hash) ON DELETE SET NULL,
 deadline INTEGER
);
CREATE TRIGGER cancel_device_switch AFTER UPDATE OF disabled, role, password_hash ON users BEGIN
 UPDATE device_switches SET target=NULL, requested_by=NULL, deadline=NULL WHERE target=NEW.id;
END;
