CREATE TABLE favorites (
 id INTEGER PRIMARY KEY,
 user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 media_id INTEGER REFERENCES media_items(id) ON DELETE CASCADE,
 series_id INTEGER REFERENCES tv_series(id) ON DELETE CASCADE,
 CHECK ((media_id IS NULL) <> (series_id IS NULL)),
 UNIQUE(user_id,media_id),
 UNIQUE(user_id,series_id)
);
