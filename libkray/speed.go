package libkray

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	xnet "github.com/xtls/xray-core/common/net"
	"github.com/xtls/xray-core/core"
)

const pingTimeout = 5 * time.Second

// Variables, so the tests can shorten them.
var (
	connectTimeout = 15 * time.Second
	transferTime   = 6 * time.Second
	warmUp         = 1500 * time.Millisecond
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

// errTimeUp ends a transfer that has run for as long as it should.
var errTimeUp = errors.New("time is up")

// meter counts the bytes of one transfer. The first moments are left out of the
// speed when it runs long enough: the connection is still speeding up then, and
// an upload first fills the buffers on the phone much faster than it really sends.
type meter struct {
	mu     sync.Mutex
	n      *atomic.Int64
	timer  *time.Timer
	first  time.Time
	mark   time.Time
	marked int64
}

// begin starts the clock; until then the timer only guards the connecting.
func (m *meter) begin() {
	m.mu.Lock()
	defer m.mu.Unlock()
	if m.first.IsZero() {
		m.first = time.Now()
		m.timer.Reset(transferTime)
	}
}

func (m *meter) add(n int) {
	m.mu.Lock()
	defer m.mu.Unlock()
	total := m.n.Add(int64(n))
	if now := time.Now(); m.mark.IsZero() && now.Sub(m.first) >= warmUp {
		m.mark, m.marked = now, total
	}
}

func (m *meter) Write(p []byte) (int, error) {
	m.add(len(p))
	return len(p), nil
}

// whole is the speed from the first byte until now.
func (m *meter) whole() int64 {
	m.mu.Lock()
	defer m.mu.Unlock()
	return bitsPerSecond(m.n.Load(), time.Since(m.first))
}

// steady is the speed after the warm-up, or the whole speed of a short transfer.
func (m *meter) steady() int64 {
	m.mu.Lock()
	took := time.Since(m.mark)
	if m.mark.IsZero() || took < warmUp/2 {
		m.mu.Unlock()
		return m.whole()
	}
	defer m.mu.Unlock()
	return bitsPerSecond(m.n.Load()-m.marked, took)
}

func (m *meter) started() bool {
	m.mu.Lock()
	defer m.mu.Unlock()
	return !m.first.IsZero() && m.n.Load() > 0
}

func (s *Session) transfer() (context.Context, *meter, func()) {
	s.bytes.Store(0)
	ctx, cancel := context.WithCancelCause(s.ctx)
	m := &meter{n: &s.bytes, timer: time.AfterFunc(connectTimeout, func() { cancel(errTimeUp) })}
	return ctx, m, func() { m.timer.Stop(); cancel(nil) }
}

// ended turns the error of a transfer into its speed when it only ran out of time.
func (m *meter) ended(ctx context.Context, err error) (int64, error) {
	if !errors.Is(context.Cause(ctx), errTimeUp) {
		return -1, err
	}
	if !m.started() {
		return -1, errors.New("timeout: the test server didn't answer")
	}
	return m.steady(), nil
}

// Download reads url for up to 6 s and returns the speed in bits per second.
func (s *Session) Download(url string) (int64, error) {
	ctx, m, stop := s.transfer()
	defer stop()
	resp, err := s.do(ctx, "GET", url, nil, 0)
	if err != nil {
		return m.ended(ctx, err)
	}
	defer resp.Body.Close()
	m.begin()
	if _, err = io.Copy(m, resp.Body); err != nil {
		return m.ended(ctx, err)
	}
	return m.steady(), nil
}

// upload is a body of zeros that counts what has been taken from it.
type upload struct {
	left int64
	m    *meter
}

func (u *upload) Read(p []byte) (int, error) {
	if u.left <= 0 {
		return 0, io.EOF
	}
	u.m.begin()
	if int64(len(p)) > u.left {
		p = p[:u.left]
	}
	clear(p)
	u.left -= int64(len(p))
	u.m.add(len(p))
	return len(p), nil
}

// Upload sends up to size bytes to url for up to 6 s and returns the speed in
// bits per second. When everything fits, it's timed until the server has answered.
func (s *Session) Upload(url string, size int64) (int64, error) {
	ctx, m, stop := s.transfer()
	defer stop()
	resp, err := s.do(ctx, "POST", url, &upload{left: size, m: m}, size)
	if err != nil {
		return m.ended(ctx, err)
	}
	bps := m.whole()
	io.Copy(io.Discard, io.LimitReader(resp.Body, 65536))
	resp.Body.Close()
	return bps, nil
}
