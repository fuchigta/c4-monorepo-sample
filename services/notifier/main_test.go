package main

import (
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func newTestServer() *server {
	return &server{now: func() time.Time { return time.Date(2027, 1, 5, 9, 0, 0, 0, time.UTC) }, log: slog.New(slog.NewTextHandler(io.Discard, nil))}
}

func TestNotifyRoutesToRecipientsByApprovalRoute(t *testing.T) {
	cases := []struct {
		body       string
		wantStatus int
		wantInBody string
	}{
		{`{"requestId":"TR-0001","applicant":"e-001","route":"ManagerApproval","estimatedCost":50000}`, http.StatusAccepted, `"recipients":["m-001"]`},
		{`{"requestId":"TR-0002","applicant":"e-001","route":"ExecutiveApproval","estimatedCost":150000}`, http.StatusAccepted, `"recipients":["x-001"]`},
		{`{"requestId":"TR-0003","applicant":"e-001","route":"Unknown","estimatedCost":1}`, http.StatusBadRequest, `InvalidInput`},
		{`{"requestId":"TR-0004","applicant":"e-001","route":"ManagerApproval","extra":1}`, http.StatusBadRequest, `unknown field`},
	}
	s := newTestServer()
	for _, c := range cases {
		rec := httptest.NewRecorder()
		s.routes().ServeHTTP(rec, httptest.NewRequest(http.MethodPost, "/approval-requests", strings.NewReader(c.body)))
		if rec.Code != c.wantStatus || !strings.Contains(rec.Body.String(), c.wantInBody) {
			t.Errorf("%s: got %d %s", c.body, rec.Code, rec.Body.String())
		}
	}
	if len(s.sent) != 2 {
		t.Errorf("sent = %d, want 2", len(s.sent))
	}
}
