FROM golang:1.26-bookworm AS build
WORKDIR /build
COPY server/go.mod server/go.sum ./
RUN go mod download
COPY server/ ./
ARG TARGETOS=linux
ARG TARGETARCH
ARG TARGETVARIANT
RUN CGO_ENABLED=0 GOOS=${TARGETOS} GOARCH=${TARGETARCH} GOARM=${TARGETVARIANT#v} go build -trimpath -ldflags='-s -w' -o /lvf ./cmd/lvf

FROM debian:bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg ca-certificates && rm -rf /var/lib/apt/lists/* && useradd -u 10001 -m lvf && mkdir /state && chown lvf /state
COPY --from=build /lvf /usr/local/bin/lvf
USER lvf
WORKDIR /state
ENTRYPOINT ["/usr/local/bin/lvf"]
CMD ["-config", "/etc/lvf/config.json"]
