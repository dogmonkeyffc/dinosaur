package store

import (
	"context"
	"time"
)

func (s *Store) SetAPKToken(ctx context.Context, userID int64, hash string, expiry time.Time) error {
	if hash == "" {
		_, err := s.DB.ExecContext(ctx, "DELETE FROM apk_tokens WHERE user_id=?", userID)
		return err
	}
	_, err := s.DB.ExecContext(ctx, `INSERT INTO apk_tokens VALUES(?,?,?) ON CONFLICT(user_id)
 DO UPDATE SET token_hash=excluded.token_hash,expires_at=excluded.expires_at`, userID, hash, expiry.Unix())
	return err
}

func (s *Store) ValidAPKToken(ctx context.Context, hash string) (bool, error) {
	var ok bool
	err := s.DB.QueryRowContext(ctx, `SELECT EXISTS(SELECT 1 FROM apk_tokens t JOIN users u ON u.id=t.user_id
 WHERE token_hash=? AND expires_at>? AND u.disabled=0 AND u.role='admin')`, hash, time.Now().Unix()).Scan(&ok)
	return ok, err
}
