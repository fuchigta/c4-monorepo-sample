// Command notifier は承認依頼の通知サービス（C4 モデルの「通知サービス」コンテナ）。
//
// api（apps/api）が申請の提出に成功すると POST /approval-requests を呼ぶ。notifier は承認ルートから
// 宛先（部長承認 → 部長、役員承認 → 役員）を決めて通知する。サンプルなので「通知」は標準出力への
// ログと、GET /approval-requests で見られるメモリ上の送信記録だけ。仕様: docs/wiki/notification-spec.md
package main

import (
	"encoding/json"
	"errors"
	"flag"
	"log/slog"
	"net/http"
	"os"
	"sync"
	"time"
)

// ApprovalRequest は api から届く承認依頼（英語キー。api のワイヤ形式と同じ語彙）。
type ApprovalRequest struct {
	RequestID     string `json:"requestId"`
	Applicant     string `json:"applicant"`
	Route         string `json:"route"` // "ManagerApproval" | "ExecutiveApproval"
	EstimatedCost int64  `json:"estimatedCost"`
}

// Notification は送った通知 1 件の記録。
type Notification struct {
	ApprovalRequest
	Recipients []string  `json:"recipients"`
	SentAt     time.Time `json:"sentAt"`
}

// recipientsByRoute は承認ルートごとの宛先。本来は社員台帳から引く（api の InMemoryEmployeeDirectory と同じ固定値）。
var recipientsByRoute = map[string][]string{
	"ManagerApproval":   {"m-001"},
	"ExecutiveApproval": {"x-001"},
}

func (r ApprovalRequest) validate() error {
	if r.RequestID == "" || r.Applicant == "" {
		return errors.New("requestId and applicant are required")
	}
	if _, ok := recipientsByRoute[r.Route]; !ok {
		return errors.New("route must be ManagerApproval or ExecutiveApproval")
	}
	return nil
}

type server struct {
	mu   sync.Mutex
	sent []Notification
	now  func() time.Time
	log  *slog.Logger
}

func (s *server) routes() *http.ServeMux {
	mux := http.NewServeMux()
	mux.HandleFunc("POST /approval-requests", s.handleNotify)
	mux.HandleFunc("GET /approval-requests", s.handleList)
	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(http.StatusNoContent) })
	return mux
}

func (s *server) handleNotify(w http.ResponseWriter, r *http.Request) {
	var req ApprovalRequest
	dec := json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<16))
	dec.DisallowUnknownFields()
	if err := dec.Decode(&req); err != nil {
		writeJSON(w, http.StatusBadRequest, map[string]string{"type": "InvalidInput", "message": err.Error()})
		return
	}
	if err := req.validate(); err != nil {
		writeJSON(w, http.StatusBadRequest, map[string]string{"type": "InvalidInput", "message": err.Error()})
		return
	}
	n := Notification{ApprovalRequest: req, Recipients: recipientsByRoute[req.Route], SentAt: s.now()}
	s.mu.Lock()
	s.sent = append(s.sent, n)
	s.mu.Unlock()
	s.log.Info("承認依頼を通知", "requestId", n.RequestID, "route", n.Route, "recipients", n.Recipients)
	writeJSON(w, http.StatusAccepted, n)
}

func (s *server) handleList(w http.ResponseWriter, _ *http.Request) {
	s.mu.Lock()
	sent := append([]Notification(nil), s.sent...)
	s.mu.Unlock()
	writeJSON(w, http.StatusOK, sent)
}

func writeJSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}

func main() {
	addr := flag.String("addr", ":18081", "listen address")
	flag.Parse()
	logger := slog.New(slog.NewJSONHandler(os.Stdout, nil))
	s := &server{now: time.Now, log: logger}
	srv := &http.Server{Addr: *addr, Handler: s.routes(), ReadHeaderTimeout: 5 * time.Second}
	logger.Info("notifier listening", "addr", *addr)
	if err := srv.ListenAndServe(); err != nil {
		logger.Error("server stopped", "err", err)
		os.Exit(1)
	}
}
