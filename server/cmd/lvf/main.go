package main

import (
	"context"
	"crypto/rand"
	"crypto/sha256"
	"encoding/hex"
	"flag"
	"fmt"
	"localvideofeed/server/internal/lvf"
	"log/slog"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"
)

func main() {
	config := flag.String("config", "config.json", "configuration file")
	token := flag.Bool("generate-token", false, "print a new access token and its config hash")
	backup := flag.String("backup", "", "consistent SQLite backup; destination must not exist")
	flag.Parse()
	if *token {
		b := make([]byte, 32)
		if _, e := rand.Read(b); e != nil {
			os.Exit(1)
		}
		value := hex.EncodeToString(b)
		hash := sha256.Sum256([]byte(value))
		fmt.Printf("Token (store on client): %s\ntokenHash (store in config): %x\n", value, hash)
		return
	}
	c, e := lvf.LoadConfig(*config)
	if e != nil {
		slog.Error("configuration rejected", "reason", e.Error())
		os.Exit(1)
	}
	if *backup != "" {
		db, e := lvf.OpenStore(c.Database)
		if e != nil {
			slog.Error("cannot open catalog")
			os.Exit(1)
		}
		defer db.Close()
		if _, e = os.Stat(*backup); !os.IsNotExist(e) {
			slog.Error("backup destination must not exist")
			os.Exit(1)
		}
		if _, e = db.Exec("VACUUM INTO ?", *backup); e != nil {
			slog.Error("backup failed")
			os.Exit(1)
		}
		slog.Info("backup complete")
		return
	}
	app, e := lvf.New(c)
	if e != nil {
		slog.Error("startup failed")
		os.Exit(1)
	}
	defer app.Close()
	app.Start()
	srv := &http.Server{Addr: c.Listen, Handler: app.Handler(), ReadHeaderTimeout: 5 * time.Second, ReadTimeout: 15 * time.Second, IdleTimeout: 60 * time.Second, MaxHeaderBytes: 16 << 10}
	done := make(chan os.Signal, 1)
	signal.Notify(done, syscall.SIGINT, syscall.SIGTERM)
	go func() {
		<-done
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		defer cancel()
		_ = srv.Shutdown(ctx)
	}()
	slog.Info("listening", "address", c.Listen, "version", lvf.Version)
	if e = srv.ListenAndServe(); e != nil && e != http.ErrServerClosed {
		slog.Error("http server failed")
	}
}
