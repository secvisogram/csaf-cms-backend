FROM golang:1.27.5-alpine3.24@sha256:73ccbb50bd7aee45389a12248d61e76f144a841429551fd6208201b535b09868 AS base

RUN apk add bash make wget git
RUN mkdir /app
COPY compile.sh /app/compile.sh
WORKDIR /app
ARG TAG=v3.7.1
ENV TAG=${TAG}
RUN bash /app/compile.sh

# Create provider image
FROM golang:1.27.5-alpine3.24@sha256:73ccbb50bd7aee45389a12248d61e76f144a841429551fd6208201b535b09868 AS csaf_uploader

COPY --from=base /app/csaf/bin-linux-amd64/csaf_uploader /opt/csaf_uploader
COPY --from=base /version /version
