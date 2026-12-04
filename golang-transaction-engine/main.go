package main

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"log"
	"net/http"
	"sync"
	"time"
)

type Card struct {
	CardNumber string  `json:"cardNumber"`
	CardHolder string  `json:"cardHolder"`
	PinHash    string  `json:"-"`
	Balance    float64 `json:"balance"`
	Status     string  `json:"status"`
}

type Transaction struct {
	TransactionID string    `json:"transactionId"`
	CardNumber    string    `json:"cardNumber"`
	Type          string    `json:"type"`
	Amount        float64   `json:"amount"`
	Status        string    `json:"status"`
	RespCode      string    `json:"respCode"`
	Timestamp     time.Time `json:"timestamp"`
}

type TransactionRequest struct {
	CardNumber string  `json:"cardNumber"`
	Pin        string  `json:"pin"`
	Type       string  `json:"type"`
	Amount     float64 `json:"amount"`
}

type TransactionResponse struct {
	Status   string   `json:"status"`
	RespCode string   `json:"respCode"`
	Balance  *float64 `json:"balance,omitempty"`
	Message  string   `json:"message,omitempty"`
}

var (
	cards = map[string]*Card{}

	transactions = map[string][]Transaction{}

	txnCounter = 0

	mu sync.Mutex
)

func hashPIN(pin string) string {
	sum := sha256.Sum256([]byte(pin))
	return hex.EncodeToString(sum[:])
}

func writeJSON(w http.ResponseWriter, statusCode int, data any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(statusCode)
	json.NewEncoder(w).Encode(data)
}

func fail(code, message string) TransactionResponse {
	return TransactionResponse{Status: "FAILED", RespCode: code, Message: message}
}

func recordTransaction(req TransactionRequest, status, respCode string) {
	txnCounter++
	txn := Transaction{
		TransactionID: fmt.Sprintf("TXN%04d", txnCounter),
		CardNumber:    req.CardNumber,
		Type:          req.Type,
		Amount:        req.Amount,
		Status:        status,
		RespCode:      respCode,
		Timestamp:     time.Now(),
	}
	transactions[req.CardNumber] = append(transactions[req.CardNumber], txn)

	log.Printf("%s card=%s type=%s amount=%.2f status=%s code=%s",
		txn.TransactionID, txn.CardNumber, txn.Type, txn.Amount, status, respCode)
}

func transactionHandler(w http.ResponseWriter, r *http.Request) {
	var req TransactionRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		writeJSON(w, http.StatusBadRequest, fail("30", "Invalid request format"))
		return
	}

	mu.Lock()
	defer mu.Unlock()

	reject := func(code, message string) {
		recordTransaction(req, "FAILED", code)
		writeJSON(w, http.StatusOK, fail(code, message))
	}

	card, found := cards[req.CardNumber]
	if !found {
		reject("05", "Invalid card")
		return
	}

	if card.Status != "ACTIVE" {
		reject("62", "Card blocked")
		return
	}

	if hashPIN(req.Pin) != card.PinHash {
		reject("06", "Invalid PIN")
		return
	}

	if req.Type != "withdraw" && req.Type != "topup" {
		reject("12", "Invalid transaction type")
		return
	}

	if req.Amount <= 0 {
		reject("13", "Invalid amount")
		return
	}

	if req.Type == "withdraw" && card.Balance < req.Amount {
		reject("99", "Insufficient balance")
		return
	}

	if req.Type == "withdraw" {
		card.Balance -= req.Amount
	} else {
		card.Balance += req.Amount
	}

	recordTransaction(req, "SUCCESS", "00")
	newBalance := card.Balance
	writeJSON(w, http.StatusOK, TransactionResponse{
		Status:   "SUCCESS",
		RespCode: "00",
		Balance:  &newBalance,
	})
}

func balanceHandler(w http.ResponseWriter, r *http.Request) {
	cardNumber := r.PathValue("cardNumber")

	mu.Lock()
	defer mu.Unlock()

	card, found := cards[cardNumber]
	if !found {
		writeJSON(w, http.StatusNotFound, fail("05", "Invalid card"))
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"cardNumber": card.CardNumber,
		"cardHolder": card.CardHolder,
		"balance":    card.Balance,
		"status":     card.Status,
	})
}

func historyHandler(w http.ResponseWriter, r *http.Request) {
	cardNumber := r.PathValue("cardNumber")

	mu.Lock()
	defer mu.Unlock()

	history := transactions[cardNumber]
	if history == nil {
		history = []Transaction{}
	}
	writeJSON(w, http.StatusOK, history)
}

func main() {
	cards["4123456789012345"] = &Card{
		CardNumber: "4123456789012345",
		CardHolder: "John Doe",
		PinHash:    hashPIN("1234"),
		Balance:    1000,
		Status:     "ACTIVE",
	}
	cards["4987654321098765"] = &Card{
		CardNumber: "4987654321098765",
		CardHolder: "Jane Smith",
		PinHash:    hashPIN("4321"),
		Balance:    500,
		Status:     "BLOCKED",
	}

	mux := http.NewServeMux()
	mux.HandleFunc("POST /api/transaction", transactionHandler)
	mux.HandleFunc("GET /api/card/balance/{cardNumber}", balanceHandler)
	mux.HandleFunc("GET /api/card/transactions/{cardNumber}", historyHandler)

	log.Println("Transaction engine running on http://localhost:8080")
	log.Fatal(http.ListenAndServe(":8080", mux))
}
