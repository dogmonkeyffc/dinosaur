CREATE TABLE tv_subtitles (
    id INTEGER PRIMARY KEY CHECK(id = 1),
    scale_percent INTEGER NOT NULL CHECK(scale_percent BETWEEN 75 AND 250)
);
INSERT INTO tv_subtitles(id, scale_percent) VALUES (1, 200);
