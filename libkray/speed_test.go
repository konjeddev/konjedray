package libkray

import (
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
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

func TestTransfersStopOnTime(t *testing.T) {
	c, r, w := connectTimeout, transferTime, warmUp
	connectTimeout, transferTime, warmUp = 700*time.Millisecond, 1200*time.Millisecond, 400*time.Millisecond
	defer func() { connectTimeout, transferTime, warmUp = c, r, w }()

	// 100 KB every 20 ms is 40 Mbit/s, after a much faster first burst
	const step, pause, want = 100_000, 20 * time.Millisecond, 40e6
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/down":
			w.Write(make([]byte, 5_000_000))
			for tick := time.NewTicker(pause); ; <-tick.C {
				if _, err := w.Write(make([]byte, step)); err != nil {
					return
				}
				w.(http.Flusher).Flush()
			}
		case "/up":
			for tick := time.NewTicker(pause); ; <-tick.C {
				if _, err := io.CopyN(io.Discard, r.Body, step); err != nil {
					return
				}
			}
		case "/refused":
			w.WriteHeader(403)
		case "/silent":
			time.Sleep(2 * time.Second)
		}
	}))
	defer srv.Close()
	s, err := OpenSession(`{"outbounds":[{"tag":"proxy","protocol":"freedom","settings":{"finalRules":[{"action":"allow"}]}}]}`)
	if err != nil {
		t.Fatal(err)
	}
	defer s.Close()

	near := func(name string, run func() (int64, error)) {
		start := time.Now()
		bps, err := run()
		took := time.Since(start)
		t.Logf("%s: %.1f Mbit/s in %v", name, float64(bps)/1e6, took)
		if err != nil || took > 2*time.Second {
			t.Fatal(name, err, took)
		}
		if float64(bps) < want*0.4 || float64(bps) > want*2 {
			t.Fatalf("%s: got %d, want about %.0f", name, bps, want)
		}
	}
	near("download", func() (int64, error) { return s.Download(srv.URL + "/down") })
	near("upload", func() (int64, error) { return s.Upload(srv.URL+"/up", 50_000_000) })
	if _, err := s.Download(srv.URL + "/refused"); err == nil || !strings.Contains(err.Error(), "unexpected status 403") {
		t.Fatal(err)
	}
	if _, err := s.Download(srv.URL + "/silent"); err == nil || !strings.Contains(err.Error(), "timeout") {
		t.Fatal(err)
	}
}
