package libkray

import (
	"io"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestSessionThroughCore(t *testing.T) {
	var received int64
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/down":
			w.Write(make([]byte, 3_000_000))
		case "/up":
			received, _ = io.Copy(io.Discard, r.Body)
		case "/slow":
			time.Sleep(10 * time.Second)
		default:
			w.WriteHeader(204)
		}
	}))
	defer srv.Close()

	s, err := OpenSession(`{"outbounds":[{"tag":"proxy","protocol":"freedom","settings":{"finalRules":[{"action":"allow"}]}}]}`)
	if err != nil {
		t.Fatal(err)
	}
	defer s.Close()
	if ms, err := s.Ping(srv.URL); err != nil || ms < 1 {
		t.Fatal(ms, err)
	}
	if bps, err := s.Download(srv.URL + "/down"); err != nil || bps <= 0 || s.Bytes() != 3_000_000 {
		t.Fatal(bps, err, s.Bytes())
	}
	if bps, err := s.Upload(srv.URL+"/up", 2_000_000); err != nil || bps <= 0 || received != 2_000_000 {
		t.Fatal(bps, err, received)
	}
	done := make(chan error, 1)
	go func() { _, err := s.Ping(srv.URL + "/slow"); done <- err }()
	time.Sleep(200 * time.Millisecond)
	s.Close()
	select {
	case err := <-done:
		if err == nil {
			t.Fatal("ping survived Close")
		}
	case <-time.After(2 * time.Second):
		t.Fatal("Close did not stop the ping")
	}
}
