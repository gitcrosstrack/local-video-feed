GO ?= go
.PHONY: test build release android

test:
	cd server && $(GO) test -race ./... && $(GO) vet ./...

build:
	mkdir -p dist
	cd server && CGO_ENABLED=0 $(GO) build -trimpath -ldflags='-s -w' -o ../dist/lvf ./cmd/lvf

release:
	mkdir -p dist
	cd server && CGO_ENABLED=0 GOOS=linux GOARCH=arm GOARM=7 $(GO) build -trimpath -ldflags='-s -w' -o ../dist/lvf-linux-armv7 ./cmd/lvf
	cd server && CGO_ENABLED=0 GOOS=linux GOARCH=arm64 $(GO) build -trimpath -ldflags='-s -w' -o ../dist/lvf-linux-arm64 ./cmd/lvf
	cd server && CGO_ENABLED=0 GOOS=linux GOARCH=amd64 $(GO) build -trimpath -ldflags='-s -w' -o ../dist/lvf-linux-amd64 ./cmd/lvf
	python3 testdata/release_manifest.py

android:
	cd android && ./gradlew assembleDebug testDebugUnitTest lintDebug
