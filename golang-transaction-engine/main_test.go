package main

import (
	"encoding/json"
	"io"
	"log"
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"sync"
	"testing"
)

func TestMain(m *testing.M) {
	log.SetOutput(io.Discard)
	os.Exit(m.Run())
}

func setup() *http.ServeMux {
	cards = map[string]*Card{
		"4123456789012345": {CardNumber: "4123456789012345", CardHolder: "John Doe", PinHash: hashPIN("1234"), Balance: 1000, Status: "ACTIVE"},
		"4987654321098765": {CardNumber: "4987654321098765", CardHolder: "Jane Smith", PinHash: hashPIN("4321"), Balance: 500, Status: "BLOCKED"},
	}
	transactions = map[string][]Transaction{}
	txnCounter = 0

	mux := http.NewServeMux()
	mux.HandleFunc("POST /api/transaction", transactionHandler)
	mux.HandleFunc("GET /api/card/balance/{cardNumber}", balanceHandler)
	mux.HandleFunc("GET /api/card/transactions/{cardNumber}", historyHandler)
	return mux
}

func post(t *testing.T, mux *http.ServeMux, body string) (int, TransactionResponse) {
	t.Helper()
	req := httptest.NewRequest(http.MethodPost, "/api/transaction", strings.NewReader(body))
	rec := httptest.NewRecorder()
	mux.ServeHTTP(rec, req)
	var resp TransactionResponse
	json.Unmarshal(rec.Body.Bytes(), &resp)
	return rec.Code, resp
}

func txn(card, pin, typ, amount string) string {
	return `{"cardNumber":"` + card + `","pin":"` + pin + `","type":"` + typ + `","amount":` + amount + `}`
}

func TestHashPIN(t *testing.T) {
	want := "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4"
	if got := hashPIN("1234"); got != want {
		t.Fatalf("hashPIN(1234) = %s, want %s", got, want)
	}
}

func TestTransactionRules(t *testing.T) {
	tests := []struct {
		name     string
		body     string
		status   int
		respCode string
		balance  float64
	}{
		{"withdraw", txn("4123456789012345", "1234", "withdraw", "200"), 200, "00", 800},
		{"topup", txn("4123456789012345", "1234", "topup", "100"), 200, "00", 1100},
		{"unknown card", txn("0000000000000000", "1234", "withdraw", "200"), 200, "05", 0},
		{"blocked card", txn("4987654321098765", "4321", "withdraw", "50"), 200, "62", 0},
		{"wrong pin", txn("4123456789012345", "0000", "withdraw", "200"), 200, "06", 0},
		{"invalid type", txn("4123456789012345", "1234", "transfer", "200"), 200, "12", 0},
		{"zero amount", txn("4123456789012345", "1234", "withdraw", "0"), 200, "13", 0},
		{"negative amount", txn("4123456789012345", "1234", "topup", "-5"), 200, "13", 0},
		{"insufficient balance", txn("4123456789012345", "1234", "withdraw", "99999"), 200, "99", 0},
		{"malformed json", `{"cardNumber": "4123`, 400, "30", 0},
	}
	for _, tc := range tests {
		t.Run(tc.name, func(t *testing.T) {
			mux := setup()
			status, resp := post(t, mux, tc.body)
			if status != tc.status || resp.RespCode != tc.respCode {
				t.Fatalf("got HTTP %d code %s, want HTTP %d code %s", status, resp.RespCode, tc.status, tc.respCode)
			}
			if tc.respCode == "00" && (resp.Balance == nil || *resp.Balance != tc.balance) {
				t.Fatalf("balance = %v, want %v", resp.Balance, tc.balance)
			}
		})
	}
}

func TestFailedAttemptIsLoggedWithoutChangingBalance(t *testing.T) {
	mux := setup()
	post(t, mux, txn("4123456789012345", "0000", "withdraw", "200"))

	history := transactions["4123456789012345"]
	if len(history) != 1 || history[0].Status != "FAILED" || history[0].RespCode != "06" {
		t.Fatalf("unexpected history: %+v", history)
	}
	if cards["4123456789012345"].Balance != 1000 {
		t.Fatalf("balance changed on a failed attempt: %v", cards["4123456789012345"].Balance)
	}
}

func TestBalanceEndpoint(t *testing.T) {
	mux := setup()

	rec := httptest.NewRecorder()
	mux.ServeHTTP(rec, httptest.NewRequest(http.MethodGet, "/api/card/balance/4123456789012345", nil))
	if rec.Code != 200 || !strings.Contains(rec.Body.String(), `"balance":1000`) {
		t.Fatalf("got %d %s", rec.Code, rec.Body.String())
	}
	if strings.Contains(rec.Body.String(), "pin") || strings.Contains(rec.Body.String(), hashPIN("1234")) {
		t.Fatal("balance response leaks PIN data")
	}

	rec = httptest.NewRecorder()
	mux.ServeHTTP(rec, httptest.NewRequest(http.MethodGet, "/api/card/balance/0000000000000000", nil))
	if rec.Code != 404 {
		t.Fatalf("unknown card: got %d, want 404", rec.Code)
	}
}

func TestEmptyHistoryIsArray(t *testing.T) {
	mux := setup()
	rec := httptest.NewRecorder()
	mux.ServeHTTP(rec, httptest.NewRequest(http.MethodGet, "/api/card/transactions/1111222233334444", nil))
	if got := strings.TrimSpace(rec.Body.String()); got != "[]" {
		t.Fatalf("got %s, want []", got)
	}
}

func TestConcurrentWithdrawals(t *testing.T) {
	mux := setup()
	var wg sync.WaitGroup
	for i := 0; i < 50; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			req := httptest.NewRequest(http.MethodPost, "/api/transaction",
				strings.NewReader(txn("4123456789012345", "1234", "withdraw", "10")))
			mux.ServeHTTP(httptest.NewRecorder(), req)
		}()
	}
	wg.Wait()
	if got := cards["4123456789012345"].Balance; got != 500 {
		t.Fatalf("balance after 50 x 10 withdrawals = %v, want 500", got)
	}
}
