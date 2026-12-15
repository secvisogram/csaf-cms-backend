FROM golang:1.27.5-alpine3.24@sha256:73ccbb50bd7aee45389a12248d61e76f144a841429551fd6208201b535b09868 AS base

RUN apk add bash make wget git
RUN mkdir /app
COPY compile.sh /app/compile.sh
WORKDIR /app
ARG TAG=v3.7.1
ENV TAG=${TAG}
RUN bash /app/compile.sh

# Create provider image
FROM nginx:1.31-alpine@sha256:0563c36f94a6d3ec3584161b77859f740f7e20b4853f52c796a864ce6908e8ea AS provider

COPY --from=base /usr/local/go/ /usr/local/go/
COPY --from=base /app/csaf/bin-linux-amd64/csaf_provider /usr/lib/cgi-bin/csaf_provider.go
COPY --from=base /version /version
COPY trustedprovider-nginx.conf /etc/nginx/conf.d/default.conf
COPY fcgiwarp /docker-entrypoint.d/40-fcgiwrap.sh
RUN chmod +x /docker-entrypoint.d/40-fcgiwrap.sh

ENV PATH="/usr/local/go/bin:${PATH}"

RUN apk add --no-cache spawn-fcgi fcgiwrap

EXPOSE 80