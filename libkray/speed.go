package libkray

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"strings"
	"sync/atomic"
	"time"

	xnet "github.com/xtls/xray-core/common/net"
	"github.com/xtls/xray-core/core"
)

const (
	pingTimeout     = 5 * time.Second
	transferTimeout = 15 * time.Second
)

// Session is an HTTP client through one server, used by the server test popup.
// Close stops whatever it's doing.
type Session struct {
	client *http.Client
	ctx    context.Context
	cancel context.CancelFunc
	inst   *core.Instance
	bytes  atomic.Int64
}

func newSession(tr *http.Transport, inst *core.Instance) *Session {
	ctx, cancel := context.WithCancel(context.Background())
	return &Session{client: &http.Client{Transport: tr}, ctx: ctx, cancel: cancel, inst: inst}
}

// OpenSession starts a temporary core for the config (its inbounds removed).
func OpenSession(configJSON string) (*Session, error) {
	stripped, err := stripInbounds(configJSON)
	if err != nil {
		return nil, err
	}
	if stripped, err = PinInsecure(stripped); err != nil {
		return nil, err
	}
	cfg, err := load(stripped)
	if err != nil {
		return nil, err
	}
	inst, err := newTemporaryCore(cfg)
	if err != nil {
		restoreDialer()
		return nil, err
	}
	if err := inst.Start(); err != nil {
		inst.Close()
		restoreDialer()
		return nil, err
	}
	// A test can run for a while, so give the dialer back to the VPN right away.
	// A chain needs it until Close, to find its own hops.
	if !strings.Contains(stripped, "dialerProxy") {
		restoreDialer()
	}
	tr := &http.Transport{
		DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
			dest, err := xnet.ParseDestination(fmt.Sprintf("%s:%s", network, addr))
			if err != nil {
				return nil, err
			}
			return core.Dial(ctx, inst, dest)
		},
	}
	return newSession(tr, inst), nil
}

// OpenSocksSession uses a core that already listens on a SOCKS port (Xray 26.2.6).
func OpenSocksSession(addr string) (*Session, error) {
	_, tr, err := socksClient(addr, transferTimeout)
	if err != nil {
		return nil, err
	}
	return newSession(tr, nil), nil
}

// Close cancels a running request and shuts the temporary core down.
func (s *Session) Close() {
	s.cancel()
	s.client.CloseIdleConnections()
	if s.inst != nil {
		s.inst.Close()
		restoreDialer()
	}
}

// Bytes is how much the running (or last) download or upload has moved.
func (s *Session) Bytes() int64 {
	return s.bytes.Load()
}

func (s *Session) do(ctx context.Context, method, url string, body io.Reader, size int64) (*http.Response, error) {
	req, err := http.NewRequestWithContext(ctx, method, url, body)
	if err != nil {
		return nil, err
	}
	if body != nil {
		req.ContentLength = size
		req.Header.Set("Content-Type", "application/octet-stream")
	}
	resp, err := s.client.Do(req)
	if err != nil {
		return nil, err
	}
	if resp.StatusCode != 204 && resp.StatusCode != 200 {
		resp.Body.Close()
		return nil, fmt.Errorf("unexpected status %d", resp.StatusCode)
	}
	return resp, nil
}

// Ping is the time of one request to url in milliseconds.
func (s *Session) Ping(url string) (int64, error) {
	ctx, cancel := context.WithTimeout(s.ctx, pingTimeout)
	defer cancel()
	start := time.Now()
	resp, err := s.do(ctx, "GET", url, nil, 0)
	if err != nil {
		return -1, err
	}
	io.Copy(io.Discard, io.LimitReader(resp.Body, 65536))
	resp.Body.Close()
	return max(time.Since(start).Milliseconds(), 1), nil
}

func bitsPerSecond(n int64, took time.Duration) int64 {
	if took <= 0 {
		return 0
	}
	return int64(float64(n) * 8 / took.Seconds())
}

type counter struct{ n *atomic.Int64 }

func (c counter) Write(p []byte) (int, error) {
	c.n.Add(int64(len(p)))
	return len(p), nil
}

// Download reads url and returns the speed in bits per second. A slow server
// is cut off after 15 s and rated on what arrived.
func (s *Session) Download(url string) (int64, error) {
	s.bytes.Store(0)
	ctx, cancel := context.WithTimeout(s.ctx, transferTimeout)
	defer cancel()
	resp, err := s.do(ctx, "GET", url, nil, 0)
	if err != nil {
		return -1, err
	}
	defer resp.Body.Close()
	start := time.Now()
	_, err = io.Copy(counter{&s.bytes}, resp.Body)
	n := s.bytes.Load()
	if err != nil && (!errors.Is(ctx.Err(), context.DeadlineExceeded) || n == 0) {
		return -1, err
	}
	return bitsPerSecond(n, time.Since(start)), nil
}

// upload is a body of zeros that counts what has been taken from it.
type upload struct {
	left  int64
	n     *atomic.Int64
	start *atomic.Int64
}

func (u *upload) Read(p []byte) (int, error) {
	if u.left <= 0 {
		return 0, io.EOF
	}
	u.start.CompareAndSwap(0, time.Now().UnixNano())
	if int64(len(p)) > u.left {
		p = p[:u.left]
	}
	clear(p)
	u.left -= int64(len(p))
	u.n.Add(int64(len(p)))
	return len(p), nil
}

// Upload sends size bytes to url and returns the speed in bits per second,
// timed until the server has answered.
func (s *Session) Upload(url string, size int64) (int64, error) {
	s.bytes.Store(0)
	ctx, cancel := context.WithTimeout(s.ctx, transferTimeout)
	defer cancel()
	var start atomic.Int64
	resp, err := s.do(ctx, "POST", url, &upload{left: size, n: &s.bytes, start: &start}, size)
	began := start.Load()
	if err != nil {
		n := s.bytes.Load()
		if !errors.Is(ctx.Err(), context.DeadlineExceeded) || n == 0 || n >= size || began == 0 {
			return -1, err
		}
		return bitsPerSecond(n, time.Since(time.Unix(0, began))), nil
	}
	took := time.Since(time.Unix(0, began))
	io.Copy(io.Discard, io.LimitReader(resp.Body, 65536))
	resp.Body.Close()
	return bitsPerSecond(size, took), nil
}
