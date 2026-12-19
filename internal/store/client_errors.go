package store

import (
	"context"
	"encoding/json"

	"dinosaur/internal/diagnostics"
)

func (s *Store) SaveClientError(ctx context.Context, user int64, event diagnostics.Report) error {
	data, err := json.Marshal(event)
	if err != nil {
		return err
	}
	_, err = s.DB.ExecContext(ctx, `INSERT INTO client_errors(user_id,event_id,report) VALUES(?,?,?) ON CONFLICT DO NOTHING`, user, event.ID, string(data))
	return err
}

func (s *Store) ClientErrors(ctx context.Context) ([]diagnostics.Report, error) {
	rows, err := s.DB.QueryContext(ctx, "SELECT report FROM client_errors ORDER BY rowid DESC LIMIT 200")
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	items := []diagnostics.Report{}
	for rows.Next() {
		var data string
		var event diagnostics.Report
		if err := rows.Scan(&data); err != nil {
			return nil, err
		}
		if err := json.Unmarshal([]byte(data), &event); err != nil {
			return nil, err
		}
		items = append(items, event)
	}
	return items, rows.Err()
}
