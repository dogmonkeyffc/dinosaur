package store

import (
	"context"
	"database/sql"
	"errors"
	"time"

	"dinosaur/internal/auth"
	"dinosaur/internal/deviceauth"
)

func (s *Store) OnlineTerminals(ctx context.Context) ([]deviceauth.Terminal, error) {
	return s.Terminals(ctx, false)
}
func (s *Store) Terminals(ctx context.Context, includeOffline bool) ([]deviceauth.Terminal, error) {
	now := time.Now()
	rows, err := s.DB.QueryContext(ctx, `SELECT d.device_id,d.device_name,u.id,u.username,
 COALESCE(t.username,''),COALESCE(x.seen>?,0) FROM sessions d LEFT JOIN device_switches x ON x.device_hash=d.token_hash
 JOIN users u ON u.id=d.user_id LEFT JOIN users t ON t.id=x.target AND x.deadline>? AND x.requested_by IS NOT NULL
 WHERE d.kind='device' AND d.expires_at>? AND u.disabled=0 AND (? OR x.seen>?) ORDER BY d.device_name,d.device_id`,
		now.Add(-deviceauth.OnlineWindow).Unix(), now.Unix(), now.Unix(), includeOffline, now.Add(-deviceauth.OnlineWindow).Unix())
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []deviceauth.Terminal{}
	for rows.Next() {
		var d deviceauth.Terminal
		if err := rows.Scan(&d.ID, &d.Name, &d.UserID, &d.Username, &d.Pending, &d.Online); err != nil {
			return nil, err
		}
		result = append(result, d)
	}
	return result, rows.Err()
}

func (s *Store) QueueSwitch(ctx context.Context, adminHash, id string, owner, target int64) error {
	now := time.Now()
	result, err := s.DB.ExecContext(ctx, `UPDATE device_switches SET target=?,requested_by=?,deadline=?
 WHERE device_hash IN (SELECT token_hash FROM sessions WHERE device_id=? AND user_id=? AND kind='device' AND expires_at>?)
 AND seen>? AND (deadline IS NULL OR deadline<=? OR requested_by IS NULL)
 AND EXISTS(SELECT 1 FROM users WHERE id=? AND disabled=0 AND role='user' AND id<>?)`,
		target, adminHash, now.Add(time.Minute).Unix(), id, owner, now.Unix(), now.Add(-deviceauth.OnlineWindow).Unix(), now.Unix(), target, owner)
	if err != nil {
		return err
	}
	count, err := result.RowsAffected()
	if err == nil && count != 1 {
		return deviceauth.ErrConflict
	}
	return err
}

func (s *Store) PollSwitch(ctx context.Context, hash, fresh string) (auth.User, int64, error) {
	tx, err := s.DB.BeginTx(ctx, nil)
	if err != nil {
		return auth.User{}, 0, err
	}
	defer tx.Rollback()
	now := time.Now().Unix()
	_, err = tx.ExecContext(ctx, `INSERT INTO device_switches(device_hash,seen)
 SELECT token_hash,? FROM sessions WHERE token_hash=? AND kind='device' AND expires_at>?
 ON CONFLICT(device_hash) DO UPDATE SET seen=excluded.seen WHERE seen<=?-15`, now, hash, now, now)
	if err != nil {
		return auth.User{}, 0, err
	}
	user, err := scanUser(tx.QueryRowContext(ctx, `SELECT t.id,t.username,t.password_hash,t.role,t.disabled,t.created_at
 FROM device_switches x JOIN users t ON x.target=t.id JOIN sessions a ON a.token_hash=x.requested_by
 JOIN users admin ON a.user_id=admin.id JOIN sessions d ON d.token_hash=x.device_hash
 JOIN users owner ON owner.id=d.user_id
 WHERE x.device_hash=? AND x.deadline>? AND a.expires_at>? AND a.kind='browser'
 AND admin.role='admin' AND admin.disabled=0 AND t.role='user' AND t.disabled=0
 AND d.kind='device' AND d.expires_at>? AND owner.disabled=0`, hash, now, now, now))
	if errors.Is(err, sql.ErrNoRows) {
		if err = tx.Commit(); err != nil {
			return auth.User{}, 0, err
		}
		return auth.User{}, 0, deviceauth.ErrPending
	}
	if err != nil {
		return auth.User{}, 0, err
	}
	var id, name string
	var expires int64
	err = tx.QueryRowContext(ctx, `DELETE FROM sessions WHERE token_hash=? RETURNING device_id,device_name,expires_at`, hash).Scan(&id, &name, &expires)
	if err != nil {
		return auth.User{}, 0, err
	}
	_, err = tx.ExecContext(ctx, `INSERT INTO sessions(token_hash,user_id,expires_at,created_at,kind,device_id,device_name)
 VALUES(?,?,?,?,'device',?,?)`, fresh, user.ID, expires, now, id, name)
	if err != nil {
		return auth.User{}, 0, err
	}
	_, err = tx.ExecContext(ctx, `INSERT INTO device_switches(device_hash,seen) VALUES(?,?)`, fresh, now)
	if err != nil {
		return auth.User{}, 0, err
	}
	return user, expires, tx.Commit()
}
