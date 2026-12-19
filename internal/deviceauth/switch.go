package deviceauth

import (
	"context"
	"time"

	"dinosaur/internal/auth"
)

const SessionLifetime = 90 * 24 * time.Hour

type Terminal struct {
	Online   bool   `json:"online"`
	ID       string `json:"id"`
	Name     string `json:"name"`
	UserID   int64  `json:"user_id"`
	Username string `json:"username"`
	Pending  string `json:"pending,omitempty"`
}

type SwitchRepository interface {
	PollSwitch(context.Context, string, string) (auth.User, int64, error)
}

func ReceiveSwitch(ctx context.Context, repo SwitchRepository, token string) (Session, error) {
	fresh, err := auth.NewToken()
	if err != nil {
		return Session{}, err
	}
	user, expiry, err := repo.PollSwitch(ctx, auth.TokenHash(token), auth.TokenHash(fresh))
	if err != nil {
		return Session{}, err
	}
	return Session{Token: fresh, User: user, ExpiresAt: expiry}, nil
}

const OnlineWindow = 45 * time.Second
