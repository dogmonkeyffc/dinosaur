CREATE TABLE client_errors (
 user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 event_id TEXT NOT NULL,
 report TEXT NOT NULL,
 PRIMARY KEY(user_id,event_id)
);
CREATE TRIGGER limit_client_errors AFTER INSERT ON client_errors BEGIN
 DELETE FROM client_errors WHERE rowid IN
 (SELECT rowid FROM client_errors ORDER BY rowid DESC LIMIT -1 OFFSET 200);
END;
